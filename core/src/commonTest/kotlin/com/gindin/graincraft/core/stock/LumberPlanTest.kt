package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WALNUT = "black-walnut"
private const val PIECES = 80
private const val SEED = 2024

class LumberPlanTest {
  private val profile = ShopProfile()
  private val kerf = profile.kerf
  private val nm = Length(1)

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun surfaced(label: Int, t: Length, w: Length, l: Length, wood: String = WALNUT) =
    PlanExamples.piece(
      "p$label",
      PieceLabel("WAL", listOf(label)),
      wood,
      PlanExamples.surfaced(t, w, l),
    )

  /** A face-grain strip needs `height` of thickness and rips `width`; the others as they lie. */
  private fun strip(
    id: Int,
    width: Length,
    height: Length,
    length: Length,
    orientation: PartOrientation = PartOrientation.FLAT,
  ) = StripNeed(id, WALNUT, width, height, length, orientation, listOf("1"))

  private fun plan(strips: List<StripNeed>, vararg pieces: StockPiece) =
    planLumber(strips, pieces.toList(), profile)

  private fun LumberPlan.labels() = pieces.map { it.piece.label.toString() }

  private fun PlanSection.cuts() = strips.map { it.thickness to it.rip }

  private val large = inch(1, 5, 8) to inch(1, 9, 16)
  private val small = inch(1, 9, 16) to inch(1, 1, 2)

  @Test
  fun exampleV() {
    val plan = plan(walnutOf(Examples.a), PlanExamples.wal14)
    val sections = plan.pieces.single().sections
    assertEquals(listOf(inch(23), inch(23)), sections.map { it.length })
    assertEquals(listOf(inch(1, 5, 8), inch(1, 9, 16)), sections.map { it.planedTo })
    assertEquals(listOf(large, small, small), sections[0].cuts())
    assertEquals(listOf(small), sections[1].cuts())
    assertEquals(emptyList(), plan.unplaced)
    assertFalse(plan.pieces.single().cut)
  }

  @Test
  fun exampleW() {
    val plan = plan(walnutOf(Examples.a), PlanExamples.wal14, PlanExamples.wal9)
    assertEquals(listOf("WAL 9", "WAL 14"), plan.labels())
    assertEquals(listOf(inch(23)), plan.pieces[0].sections.map { it.length })
    assertEquals(listOf(large), plan.pieces[0].sections[0].cuts())
    assertEquals(inch(1, 5, 8), plan.pieces[0].sections[0].planedTo)
    assertEquals(listOf(inch(23)), plan.pieces[1].sections.map { it.length })
    assertEquals(List(3) { small }, plan.pieces[1].sections[0].cuts())
    assertEquals(inch(1, 9, 16), plan.pieces[1].sections[0].planedTo)
    assertEquals(emptyList(), plan.unplaced)
  }

  @Test
  fun exampleX() {
    val strips =
      List(2) {
        StripNeed(
          it,
          "hard-maple",
          inch(0, 3, 4),
          inch(1, 5, 16),
          inch(18),
          PartOrientation.EDGE_ON,
          listOf("1"),
        )
      }
    val plan = plan(strips, PlanExamples.map3)
    val section = plan.pieces.single().sections.single()
    assertEquals(inch(18), section.length)
    assertEquals(inch(0, 3, 4), section.planedTo)
    assertEquals(List(2) { inch(0, 3, 4) to inch(1, 5, 16) }, section.cuts())
    assertEquals(emptyList(), plan.unplaced)
  }

  @Test
  fun exampleY() {
    val strips = stripsFor(Examples.a)
    val plan = plan(strips, PlanExamples.wal20)
    assertEquals(emptyList(), plan.pieces)
    assertEquals(strips, plan.unplaced)
    assertEquals(strips, plan.strips)
  }

  @Test
  fun exactFitAndOneNanometreShort() {
    val strips = List(2) { strip(it, inch(2), inch(0, 3, 4), inch(20)) }
    val across = inch(4) + kerf
    assertEquals(emptyList(), plan(strips, surfaced(1, inch(1), across, inch(20))).unplaced)
    assertEquals(1, plan(strips, surfaced(1, inch(1), across - nm, inch(20))).unplaced.size)
    val along = inch(40) + kerf
    assertEquals(emptyList(), plan(strips, surfaced(1, inch(1), inch(2), along)).unplaced)
    assertEquals(1, plan(strips, surfaced(1, inch(1), inch(2), along - nm)).unplaced.size)
    val thick = inch(0, 3, 4)
    assertEquals(emptyList(), plan(strips, surfaced(1, thick, across, inch(20))).unplaced)
    assertEquals(strips, plan(strips, surfaced(1, thick - nm, across, inch(20))).unplaced)
  }

  @Test
  fun edgeGrainNeverTurns() {
    val edge = strip(0, inch(0, 3, 4), inch(1, 5, 16), inch(18), PartOrientation.EDGE_ON)
    assertOnlyTheOtherWay(edge, inch(1, 5, 16), inch(0, 3, 4))
  }

  @Test
  fun faceGrainNeverTurns() {
    val face = strip(0, inch(3), inch(0, 3, 4), inch(18))
    assertOnlyTheOtherWay(face, inch(3), inch(0, 3, 4))
  }

  private fun assertOnlyTheOtherWay(need: StripNeed, t: Length, w: Length) {
    val turned = surfaced(1, t, w, inch(24))
    assertEquals(listOf(need), plan(listOf(need), turned).unplaced)
    assertFalse(need.fits(turned.size.usable(profile)))
  }

  @Test
  fun endGrainTurns() {
    val end = strip(0, inch(0, 3, 4), inch(1, 5, 16), inch(18), PartOrientation.CHEAPEST)
    for ((t, w) in listOf(inch(1, 5, 16) to inch(0, 3, 4), inch(0, 3, 4) to inch(1, 5, 16))) {
      val piece = surfaced(1, t, w, inch(24))
      val section = plan(listOf(end), piece).pieces.single().sections.single()
      assertEquals(listOf(t to w), section.cuts())
      assertTrue(end.fits(piece.size.usable(profile)))
    }
  }

  @Test
  fun aStripThatIsTooLongFitsNeitherWay() {
    val end = strip(0, inch(1), inch(2), inch(18), PartOrientation.CHEAPEST)
    val size = UsableSize(inch(4), inch(4), inch(18))
    assertTrue(end.fits(size))
    assertFalse(end.fits(size.copy(length = inch(18) - nm)))
  }

  @Test
  fun stripsGoLongestFirstThenLargestThenInOrder() {
    val strips =
      listOf(
        strip(0, inch(1), inch(1), inch(12)),
        strip(1, inch(2), inch(1), inch(20)),
        strip(2, inch(1), inch(1), inch(20)),
        strip(3, inch(2), inch(1), inch(20)),
      )
    val plan = plan(strips.reversed(), surfaced(1, inch(1), inch(12), inch(30)))
    val placed = plan.pieces.single().sections.single().strips.map { it.stripId }
    assertEquals(listOf(1, 3, 2, 0), placed)
  }

  @Test
  fun aShorterStripSharesASection() {
    val strips = listOf(strip(0, inch(2), inch(1), inch(20)), strip(1, inch(2), inch(1), inch(12)))
    val plan = plan(strips, surfaced(1, inch(1), inch(6), inch(60)))
    val section = plan.pieces.single().sections.single()
    assertEquals(inch(20), section.length)
    assertEquals(listOf(0, 1), section.strips.map { it.stripId })
  }

  @Test
  fun theLeastWasteWinsOverAShorterPiece() {
    val strips = listOf(strip(0, inch(2), inch(1), inch(20)))
    val thick = surfaced(1, inch(2), inch(3), inch(24))
    val thin = surfaced(2, inch(1), inch(8), inch(60))
    assertEquals(listOf("WAL 2"), plan(strips, thick, thin).labels())
  }

  @Test
  fun aStartedSectionComesBeforeANewOne() {
    val strips = List(2) { strip(it, inch(2), inch(1), inch(20)) }
    val first = surfaced(1, inch(1), inch(6), inch(30))
    val shorter = surfaced(2, inch(1), inch(6), inch(20))
    // The first strip takes WAL 2; the second shares its section rather than starting WAL 1.
    assertEquals(listOf("WAL 2"), plan(strips, first, shorter).labels())
  }

  @Test
  fun theSectionClosestInLengthWins() {
    // The second strip is too wide to share the first one's section; the third could join either.
    val strips =
      listOf(
        strip(0, inch(2), inch(1), inch(30)),
        strip(1, inch(2, 1, 2), inch(1), inch(20)),
        strip(2, inch(1), inch(1), inch(18)),
      )
    val plan = plan(strips, surfaced(1, inch(1), inch(4, 1, 8), inch(51)))
    val sections = plan.pieces.single().sections
    assertEquals(listOf(listOf(0), listOf(1, 2)), sections.map { s -> s.strips.map { it.stripId } })
  }

  @Test
  fun theShortestThenTheNarrowestPieceIsUsed() {
    val strips = listOf(strip(0, inch(2), inch(1), inch(20)))
    val long = surfaced(1, inch(1), inch(3), inch(60))
    val wide = surfaced(2, inch(1), inch(8), inch(24))
    val narrow = surfaced(3, inch(1), inch(3), inch(24))
    assertEquals(listOf("WAL 2"), plan(strips, long, wide).labels())
    assertEquals(listOf("WAL 3"), plan(strips, wide, narrow).labels())
  }

  @Test
  fun tiesTakeTheLowestLabelAndThenTheId() {
    val strips = listOf(strip(0, inch(2), inch(1), inch(20)))
    val nine = surfaced(9, inch(1), inch(3), inch(24))
    val fourteen = surfaced(14, inch(1), inch(3), inch(24))
    assertEquals(listOf("WAL 9"), plan(strips, fourteen, nine).labels())
    val twin = nine.copy(id = "a")
    assertEquals("a", plan(strips, nine, twin).pieces.single().piece.id)
  }

  @Test
  fun otherWoodsAreIgnored() {
    val strips = listOf(strip(0, inch(2), inch(1), inch(20)))
    val maple = surfaced(1, inch(1), inch(6), inch(30), wood = "hard-maple")
    val plan = plan(strips, maple)
    assertEquals(emptyList(), plan.pieces)
    assertEquals(strips, plan.unplaced)
  }

  @Test
  fun anEmptyRackPlacesNothing() {
    val strips = stripsFor(Examples.a)
    val plan = planLumber(strips.reversed(), emptyList(), profile)
    assertEquals(emptyList(), plan.pieces)
    assertEquals(strips, plan.unplaced)
  }

  @Test
  fun theOrderOfPiecesDoesNotMatter() {
    val strips = stripsFor(Examples.a)
    fun twin(of: StockPiece, n: Int) =
      of.copy(id = "twin$n", label = PieceLabel(of.label.code, listOf(n)))
    val maple = PlanExamples.map3.copy(size = PlanExamples.wal14.size)
    val pieces = listOf(PlanExamples.wal14, twin(PlanExamples.wal14, 15), maple, twin(maple, 4))
    val expected = planLumber(strips, pieces, profile)
    assertEquals(listOf("MAP 3", "WAL 14"), expected.labels())
    assertEquals(expected, planLumber(strips, pieces.reversed(), profile))
    assertEquals(expected, planLumber(strips, pieces.shuffled(Random(SEED)), profile))
  }

  @Test
  fun everyPatternPlansSoundly() {
    for (design in PlanExamples.buildable) {
      val strips = stripsFor(design)
      val plan = planLumber(strips, randomPieces(strips.map { it.woodId }.distinct()), profile)
      val byId = strips.associateBy { it.id }
      plan.pieces.forEach { assertSound(it, byId) }
      val inPieces = plan.pieces.flatMap { p -> p.sections.flatMap { it.strips } }
      assertEquals(
        strips.map { it.id },
        (inPieces.map { it.stripId } + plan.unplaced.map { it.id }).sorted(),
      )
      assertTrue(inPieces.isNotEmpty(), "nothing placed for ${design.pattern}")
    }
  }

  private fun assertSound(planned: PlannedPiece, strips: Map<Int, StripNeed>) {
    val usable = planned.piece.size.usable(profile)
    val used = planned.sections.map { it.length }.reduce { a, b -> a + b }
    assertTrue(used + kerf * (planned.sections.size - 1) <= usable.length)
    for (section in planned.sections) {
      val across = section.strips.map { it.rip }.reduce { a, b -> a + b }
      assertTrue(across + kerf * (section.strips.size - 1) <= usable.width)
      for (cut in section.strips) {
        val need = strips.getValue(cut.stripId)
        assertEquals(need.woodId, planned.piece.woodId)
        assertTrue(cut.thickness <= usable.thickness)
        assertTrue(need.length <= section.length)
        val edge = need.width to need.height
        val flat = need.height to need.width
        val ways =
          when (need.orientation) {
            PartOrientation.EDGE_ON -> listOf(edge)
            PartOrientation.FLAT -> listOf(flat)
            PartOrientation.CHEAPEST -> listOf(edge, flat)
          }
        assertTrue(cut.thickness to cut.rip in ways)
      }
    }
  }

  @Test
  fun agreesWithTheCheck() {
    var refused = 0
    for (design in PlanExamples.buildable) {
      val strips = stripsFor(design)
      val useless =
        randomPieces(strips.map { it.woodId }.distinct()).filter { piece ->
          checkPiece(piece.size, null, profile).fits.none { it is KindFit.Fits }
        }
      refused += useless.count { it.size.length >= profile.minPanelLength }
      val plan = planLumber(strips, useless, profile)
      val byId = strips.associateBy { it.id }
      for (cut in plan.pieces.flatMap { p -> p.sections.flatMap { it.strips } }) {
        val need = byId.getValue(cut.stripId)
        assertEquals(PartOrientation.CHEAPEST, need.orientation, "$need")
        assertTrue(minOf(need.width, need.height) < inch(0, 1, 4), "$need")
      }
    }
    assertTrue(refused > 0, "no long piece was refused by the check")
  }

  /** Lumber of the woods given, narrow and thin pieces among it. */
  private fun randomPieces(woods: List<String>): List<StockPiece> {
    val random = Random(SEED)
    val sixteenth = inch(0, 1, 16)
    fun sizeUpTo(sixteenths: Int) = sixteenth * random.nextInt(1, sixteenths + 1)
    return List(PIECES) { n ->
      val narrow = random.nextInt(3) == 0
      val width = sizeUpTo(if (narrow) 16 else 128)
      val length = inch(random.nextInt(8, 61))
      val size =
        if (random.nextInt(4) == 0)
          PlanExamples.rough(Nominal.entries.random(random), width, length)
        else PlanExamples.surfaced(sizeUpTo(if (narrow) 16 else 32), width, length)
      PlanExamples.piece("r$n", PieceLabel("WAL", listOf(n + 1)), woods.random(random), size)
    }
  }

  /** The second part is from both pieces; of the third, one copy is to buy. */
  @Test
  fun eachPartSaysWhichPiecesGiveItAndWhetherSomeIsToBuy() {
    val walnut = compiled(Examples.a).cutList.filter { it.speciesId == "black-walnut" }
    val parts = walnut + compiled(Examples.a).cutList.filter { it.speciesId == "hard-maple" }
    fun from(vararg pieces: StockPiece) =
      planLumber(stripsOf(parts), pieces.toList(), ShopProfile()).fromPieces(parts).map {
        it.labels to it.someToBuy
      }
    val bought = emptyList<String>() to true
    val maple = List(parts.size - walnut.size) { bought }
    assertEquals(
      listOf(listOf("WAL 9") to false, listOf("WAL 14") to false) + maple,
      from(PlanExamples.wal14, PlanExamples.wal9),
    )
    assertEquals(listOf(listOf("WAL 9") to false, bought) + maple, from(PlanExamples.wal9))
    val narrow = PlanExamples.wal14.copy(size = PlanExamples.wal9.size)
    val also = PlanExamples.wal20.copy(size = PlanExamples.wal9.size)
    assertEquals(
      listOf(listOf("WAL 9") to false, listOf("WAL 14", "WAL 20") to true) + maple,
      from(also, narrow, PlanExamples.wal9),
    )
    assertEquals(List(parts.size) { bought }, from())
  }
}
