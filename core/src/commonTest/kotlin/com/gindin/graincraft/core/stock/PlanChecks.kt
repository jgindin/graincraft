package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Lays the plan out on its pieces saw cut by saw cut, and fails when it can't be cut. It works from
 * the strips and the pieces alone, without the planner's own arithmetic.
 */
fun assertCanBeCut(plan: LumberPlan, offered: List<StockPiece>, profile: ShopProfile) {
  val needs = plan.strips.associateBy { it.id }
  assertEquals(plan.pieces.size, plan.pieces.map { it.piece.id }.toSet().size, "a piece twice")
  for (planned in plan.pieces) {
    assertTrue(planned.piece in offered, "${planned.piece} is not in the rack")
    assertTrue(planned.sections.isNotEmpty())
    val usable = planned.piece.size.usable(profile)
    var along = 0L
    for (section in planned.sections) {
      if (along > 0) along += profile.kerf.nanometres
      along += section.length.nanometres
      assertTrue(along <= usable.length.nanometres, "a section runs off ${planned.piece.label}")
      var across = 0L
      for (cut in section.strips) {
        if (across > 0) across += profile.kerf.nanometres
        across += cut.rip.nanometres
        assertTrue(across <= usable.width.nanometres, "a strip runs off ${planned.piece.label}")
        val need = needs.getValue(cut.stripId)
        assertEquals(need.woodId, planned.piece.woodId)
        assertTrue(need.length <= section.length, "${need.id} is longer than its section")
        assertTrue(cut.thickness <= section.planedTo && section.planedTo <= usable.thickness)
        assertTrue(cut.thickness to cut.rip in waysToLie(need), "${need.id} lies as it may not")
      }
      assertEquals(section.length, section.strips.maxOf { needs.getValue(it.stripId).length })
    }
  }
  val placed = plan.pieces.flatMap { p -> p.sections.flatMap { s -> s.strips.map { it.stripId } } }
  assertEquals(
    plan.strips.map { it.id }.sorted(),
    (placed + plan.unplaced.map { it.id }).sorted(),
    "every strip is placed or left over, once",
  )
}

/** The thickness a strip takes from the stock and the width it rips, each way it may lie. */
fun waysToLie(need: StripNeed): List<Pair<Length, Length>> {
  val edge = need.width to need.height
  val flat = need.height to need.width
  return when (need.orientation) {
    PartOrientation.EDGE_ON -> listOf(edge)
    PartOrientation.FLAT -> listOf(flat)
    PartOrientation.CHEAPEST -> listOf(edge, flat)
  }
}

/** The score of a plan whose strips are all of one wood. */
internal fun scoreOf(plan: LumberPlan, profile: ShopProfile): LayoutScore {
  val rules = LeftoverRules(profile)
  return plan.pieces.fold(LayoutScore.uncut(plan.unplaced.size)) { sum, planned ->
    sum + rules.score(planned.piece.size, planned.sections)
  }
}

/**
 * How good a plan for one wood is, worked out from the design's rules and not from the planner's
 * own score: a number for each rule, the first difference deciding, less being better. Sizes are in
 * 64ths of an inch, so the strips, the lumber and the shop must be too.
 */
internal fun rulesOf(plan: LumberPlan, shop: ShopProfile): List<Long> {
  val perPiece = plan.pieces.map { RuledPiece(it, shop) }
  return listOf(
    plan.unplaced.size.toLong(),
    perPiece.sumOf { it.woodUsed },
    perPiece.size.toLong(),
    perPiece.sumOf { it.long },
    perPiece.sumOf { it.wide },
    perPiece.sumOf { it.sections.size.toLong() },
    perPiece.sumOf { it.planedAgain },
    perPiece.sumOf { it.planerSettings },
    -(perPiece.maxOfOrNull { it.largestLeftover } ?: 0),
  )
}

internal val FIRST_DIFFERENCE: Comparator<List<Long>> = Comparator { a, b ->
  a.indices.map { a[it].compareTo(b[it]) }.firstOrNull { it != 0 } ?: 0
}

private fun Length.in64ths(): Long {
  val one = Length.inches(0, 1, 64).nanometres
  assertEquals(0, nanometres % one, "$this is not in 64ths")
  return nanometres / one
}

private class RuledPiece(planned: PlannedPiece, private val shop: ShopProfile) {
  val sections = planned.sections
  private val size = planned.piece.size
  private val surfaced = (size.thickness as? PieceThickness.Surfaced)?.thickness
  private val nominal = (size.thickness as? PieceThickness.Rough)?.nominal
  val long = size.length.in64ths()
  val wide = size.width.in64ths()

  /** Rough lumber is as thick as its name says, or as it is once surfaced if that is more. */
  private val thick =
    (surfaced ?: maxOf(nominal!!.nominalThickness, shop.surfacedThickness.getValue(nominal)))
      .in64ths()
  private val kerf = shop.kerf.in64ths()
  private val jointed = if (nominal == null) 0 else shop.roughEdgeAllowance.in64ths()
  private val end = long - sections.sumOf { it.length.in64ths() + kerf }
  private val endKept = if (keeps(size.copy(length = sixtyFourths(end)))) end else 0

  /** The offcut beside each section, by its width and length, or none if it isn't worth keeping. */
  private val edges = sections.map { s ->
    val left = wide - jointed - s.strips.sumOf { it.rip.in64ths() + kerf }
    val thickness = s.strips.maxOf { it.thickness }
    val edge = PieceSize(PieceThickness.Surfaced(thickness), sixtyFourths(left), s.length)
    Triple(thickness.in64ths(), if (keeps(edge)) left else 0, s.length.in64ths())
  }

  /** All of the piece but what is kept, each offcut as thick as the piece's thickest section. */
  val woodUsed =
    thick * wide * (long - endKept) - edges.maxOf { it.first } * edges.sumOf { (_, w, l) -> w * l }
  val largestLeftover = maxOf(thick * wide * endKept, edges.maxOf { (t, w, l) -> t * w * l })
  val planedAgain = sections.sumOf { s ->
    s.strips.count { strip -> s.strips.any { it.thickness > strip.thickness } }.toLong()
  }
  val planerSettings =
    sections
      .flatMap { s -> s.strips.map { it.thickness } }
      .filter { it != surfaced }
      .toSet()
      .size
      .toLong()

  /** No piece is under 1/16" in any dimension, and no strip's offcut is saved under 3/4" wide. */
  private fun keeps(left: PieceSize) =
    left.length >= sixtyFourths(4) &&
      ((left.thickness as? PieceThickness.Surfaced)?.thickness ?: left.length) >= sixtyFourths(4) &&
      left.width >= Length.inches(0, 3, 4) &&
      checkPiece(left, null, shop).verdict == Verdict.WORTH_KEEPING

  private fun sixtyFourths(n: Long) = Length(n * Length.inches(0, 1, 64).nanometres)
}

/** The best that any plan does by [rulesOf], by trying every strip in every place. */
internal fun bruteForce(
  strips: List<StripNeed>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
): List<Long> = BruteForce(strips, pieces, profile).best()

private class BruteForce(
  private val strips: List<StripNeed>,
  private val pieces: List<StockPiece>,
  private val profile: ShopProfile,
) {
  private val length = strips.associate { it.id to it.length }

  /** For each piece, the strips of each of its sections. */
  private val cuts = pieces.map { mutableListOf<MutableList<PlacedStrip>>() }
  private val unplaced = mutableListOf<StripNeed>()
  private val scores = mutableListOf<List<Long>>()

  fun best(): List<Long> {
    tryFrom(0)
    return scores.minWith(FIRST_DIFFERENCE)
  }

  private fun tryFrom(i: Int) {
    if (i == strips.size) {
      scores += score()
      return
    }
    for (p in pieces.indices) {
      for ((thickness, rip) in waysToLie(strips[i])) {
        if (thickness <= pieces[p].size.usable(profile).thickness) {
          tryOn(p, PlacedStrip(strips[i].id, thickness, rip), i)
        }
      }
    }
    unplaced += strips[i]
    tryFrom(i + 1)
    unplaced.removeLast()
  }

  /** In each section of the piece, and in one more. */
  private fun tryOn(p: Int, strip: PlacedStrip, i: Int) {
    for (s in 0..cuts[p].size) {
      if (s == cuts[p].size) cuts[p] += mutableListOf<PlacedStrip>()
      cuts[p][s] += strip
      if (fits(p)) tryFrom(i + 1)
      cuts[p][s].removeLast()
      if (cuts[p][s].isEmpty()) cuts[p].removeLast()
    }
  }

  private fun sectionsOf(p: Int) =
    cuts[p].map { strips ->
      PlanSection(strips.maxOf { length.getValue(it.stripId) }, strips.toList())
    }

  private fun fits(p: Int): Boolean {
    val usable = pieces[p].size.usable(profile)
    val kerf = profile.kerf.nanometres
    val along = sectionsOf(p).sumOf { it.length.nanometres + kerf } - kerf
    return along <= usable.length.nanometres &&
      cuts[p].all { strips ->
        strips.sumOf { it.rip.nanometres + kerf } - kerf <= usable.width.nanometres
      }
  }

  private fun score(): List<Long> {
    val used = pieces.indices.filter { cuts[it].isNotEmpty() }
    val planned = used.map { PlannedPiece(pieces[it], sectionsOf(it)) }
    return rulesOf(LumberPlan(strips, planned, unplaced), profile)
  }
}

internal fun LumberPlan.woods() = strips.map { it.woodId }.distinct()

/** What the plan says of one wood, as if the board had no other. */
internal fun LumberPlan.of(wood: String) =
  LumberPlan(
    strips.filter { it.woodId == wood },
    pieces.filter { it.piece.woodId == wood },
    unplaced.filter { it.woodId == wood },
  )
