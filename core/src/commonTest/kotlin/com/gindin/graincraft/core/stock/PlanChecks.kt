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
    sum + rules.score(planned.piece, planned.sections)
  }
}

/** The best score of any plan, by trying every strip in every place with no shortcuts at all. */
internal fun bruteForce(
  strips: List<StripNeed>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
): LayoutScore = BruteForce(strips, pieces, profile).best()

private class BruteForce(
  private val strips: List<StripNeed>,
  private val pieces: List<StockPiece>,
  private val profile: ShopProfile,
) {
  private val rules = LeftoverRules(profile)
  private val length = strips.associate { it.id to it.length }

  /** For each piece, the strips of each of its sections. */
  private val cuts = pieces.map { mutableListOf<MutableList<PlacedStrip>>() }
  private var unplaced = 0
  private val scores = mutableListOf<LayoutScore>()

  fun best(): LayoutScore {
    tryFrom(0)
    return scores.minWith(BEST_LAYOUT_FIRST)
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
    unplaced++
    tryFrom(i + 1)
    unplaced--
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

  private fun score() =
    pieces.indices
      .filter { cuts[it].isNotEmpty() }
      .fold(LayoutScore.uncut(unplaced)) { sum, p -> sum + rules.score(pieces[p], sectionsOf(p)) }
}
