package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Leftovers
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.leftovers
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.walnutOf
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val TOLERANCE = 1e-9

class PieceCutsTest {
  private val profile = ShopProfile()
  private val fmt = Examples.fmt
  private val woods = Woods(emptyList())

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun plan(strips: List<StripNeed>, vararg pieces: StockPiece): LumberPlan =
    planLumber(strips, pieces.toList(), profile)

  private fun LumberPlan.of(piece: StockPiece): PlannedPiece = pieces.single { it.piece == piece }

  private fun LumberPlan.steps(piece: StockPiece) = cuttingSteps(of(piece), strips, profile, fmt)

  private fun LumberPlan.leaves(piece: StockPiece) =
    leavesText(leftovers(piece.size, of(piece).sections, profile), fmt)

  /** An edge-grain maple strip: [thickness] from the piece's thickness, [rip] from its width. */
  private fun strip(id: Int, thickness: Length, rip: Length, length: Length) =
    StripNeed(id, "hard-maple", thickness, rip, length, PartOrientation.EDGE_ON, listOf("1"))

  private fun maple(thickness: Length, width: Length, length: Length) =
    PlanExamples.piece(
      "map",
      PieceLabel("MAP", listOf(1)),
      "hard-maple",
      PlanExamples.surfaced(thickness, width, length),
    )

  private val v = plan(walnutOf(Examples.a), PlanExamples.wal14)
  private val w = plan(walnutOf(Examples.a), PlanExamples.wal14, PlanExamples.wal9)

  @Test
  fun exampleVStepsNumberItsSections() {
    assertEquals(
      listOf(
        "Section 1: Crosscut 23\" from the end without the label.",
        "Joint one edge, and plane to 1-5/8\".",
        "Rip 1 strip 1-9/16\" wide and 2 strips 1-1/2\" wide.",
        "Plane the 1-1/2\" strips to 1-9/16\" thick.",
        "Section 2: Crosscut 23\" from the end without the label.",
        "Joint one edge, and plane to 1-9/16\".",
        "Rip 1 strip 1-1/2\" wide.",
      ),
      v.steps(PlanExamples.wal14),
    )
    assertEquals(
      """Leaves 8/4 × 6-1/4" × 3-3/4", 1-5/8" × 1-1/16" × 23", and 1-9/16" × 4-3/8" × 23"""",
      v.leaves(PlanExamples.wal14),
    )
  }

  @Test
  fun exampleWStepsAreTheDesigns() {
    assertEquals(
      listOf(
        "Crosscut 23\" from the end without the label.",
        "Joint one edge, and plane to 1-9/16\".",
        "Rip 3 strips 1-1/2\" wide.",
      ),
      w.steps(PlanExamples.wal14),
    )
    assertEquals(
      """Leaves 8/4 × 6-1/4" × 26-7/8", and 1-9/16" × 1-1/8" × 23"""",
      w.leaves(PlanExamples.wal14),
    )
    assertEquals(
      listOf(
        "Crosscut 23\" from the end without the label.",
        "Plane to 1-5/8\".",
        "Rip 1 strip 1-9/16\" wide.",
      ),
      w.steps(PlanExamples.wal9),
    )
  }

  @Test
  fun exampleXSteps() {
    val strips = List(2) { strip(it, inch(0, 3, 4), inch(1, 5, 16), inch(18)) }
    assertEquals(
      listOf(
        "Crosscut 18\" from the end without the label.",
        "Joint one edge, and plane to 3/4\".",
        "Rip 2 strips 1-5/16\" wide.",
      ),
      plan(strips, PlanExamples.map3).steps(PlanExamples.map3),
    )
  }

  @Test
  fun aSurfacedPieceAlreadyToSizeIsOnlyRippedToTheSixtyFourth() {
    val piece = maple(inch(0, 3, 4), inch(3), inch(18))
    val strips = listOf(strip(0, inch(0, 3, 4), inch(1, 17, 64), inch(18)))
    assertEquals(listOf("Rip 1 strip 1-17/64\" wide."), plan(strips, piece).steps(piece))
  }

  @Test
  fun shorterStripsAreCutToLengthAfterRipping() {
    val piece = maple(inch(0, 3, 4), inch(6), inch(23))
    val strips =
      listOf(
        strip(0, inch(0, 3, 4), inch(1), inch(23)),
        strip(1, inch(0, 3, 4), inch(1), inch(18)),
        strip(2, inch(0, 3, 4), inch(1), inch(18)),
        strip(3, inch(0, 3, 4), inch(1), inch(12)),
      )
    assertEquals(
      listOf(
        "Rip 4 strips 1\" wide.",
        "Cut 2 strips to 18\" long.",
        "Cut 1 strip to 12\" long.",
      ),
      plan(strips, piece).steps(piece),
    )
  }

  @Test
  fun thinnerStripsArePlanedInGroups() {
    val piece = maple(inch(1), inch(12), inch(20))
    val strips =
      listOf(
        strip(0, inch(1), inch(3), inch(20)),
        strip(1, inch(0, 3, 4), inch(2), inch(20)),
        strip(2, inch(0, 1, 2), inch(1), inch(20)),
      )
    assertEquals(
      listOf(
        """Rip 1 strip 3" wide, 1 strip 2" wide and 1 strip 1" wide.""",
        "Plane the 2\" strip to 3/4\" thick.",
        "Plane the 1\" strip to 1/2\" thick.",
      ),
      plan(strips, piece).steps(piece),
    )
  }

  /** A surfaced 1" maple piece, so that only the strips' own planing shows. */
  private fun stepsFromOneInch(vararg strips: StripNeed): List<String> {
    val piece = maple(inch(1), inch(12), inch(23))
    return plan(strips.toList(), piece).steps(piece)
  }

  @Test
  fun thinnerStripsSharingARipWithAThickOneArePlanedByNumber() {
    val rip = inch(1, 5, 16)
    assertEquals(
      listOf("Rip 3 strips 1-5/16\" wide.", "Plane strips 2 and 3 to 3/4\" thick."),
      stepsFromOneInch(
        strip(0, inch(1), rip, inch(23)),
        strip(1, inch(0, 3, 4), rip, inch(23)),
        strip(2, inch(0, 3, 4), rip, inch(23)),
      ),
    )
  }

  @Test
  fun twoThinnerThicknessesAtOneRipAreNamedOneByOne() {
    assertEquals(
      listOf(
        "Rip 3 strips 2\" wide.",
        "Plane strip 2 to 3/4\" thick.",
        "Plane strip 3 to 1/2\" thick.",
      ),
      stepsFromOneInch(
        strip(0, inch(1), inch(2), inch(23)),
        strip(1, inch(0, 3, 4), inch(2), inch(23)),
        strip(2, inch(0, 1, 2), inch(2), inch(23)),
      ),
    )
  }

  @Test
  fun aShorterStripAmongDifferentRipsIsCutByNumber() {
    assertEquals(
      listOf(
        "Rip 1 strip 2\" wide and 2 strips 1\" wide.",
        "Cut strips 2 and 3 to 18\" long.",
      ),
      stepsFromOneInch(
        strip(0, inch(1), inch(2), inch(23)),
        strip(1, inch(1), inch(1), inch(18)),
        strip(2, inch(1), inch(1), inch(18)),
      ),
    )
  }

  @Test
  fun aShorterStripOfAnotherThicknessIsCutByNumber() {
    assertEquals(
      listOf(
        "Rip 2 strips 1\" wide.",
        "Plane strip 2 to 3/4\" thick.",
        "Cut strip 2 to 18\" long.",
      ),
      stepsFromOneInch(
        strip(0, inch(1), inch(1), inch(23)),
        strip(1, inch(0, 3, 4), inch(1), inch(18)),
      ),
    )
  }

  @Test
  fun theLastSectionThatUsesWhatRemainsIsNotCrosscut() {
    val piece =
      PlanExamples.wal14.copy(
        size = PlanExamples.wal14.size.copy(length = inch(46) + profile.kerf),
      )
    val steps = plan(walnutOf(Examples.a), piece).steps(piece)
    assertEquals("Section 1: Crosscut 23\" from the end without the label.", steps.first())
    assertEquals(
      listOf("Section 2: Joint one edge, and plane to 1-9/16\".", "Rip 1 strip 1-1/2\" wide."),
      steps.takeLast(2),
    )
    assertEquals(1, steps.count { "Crosscut" in it })
  }

  @Test
  fun nothingLeftHasNoText() {
    assertNull(leavesText(Leftovers(null, listOf(null)), fmt))
  }

  private fun diagram(plan: LumberPlan, piece: StockPiece) =
    cuttingDiagram(plan.of(piece), plan.strips, woods, profile, fmt)

  private val Diagram.boxes
    get() = elements.filterIsInstance<DiagramElement.Box>()

  /** A box as `x, y, w, h` from the board's top-left corner at the labelled end. */
  private fun onBoard(b: DiagramElement.Box) =
    listOf(b.x - MARGIN, b.y - MARGIN - LABEL_HEIGHT, b.w, b.h)

  private fun assertBoxes(expected: List<List<Double>>, actual: List<List<Double>>) {
    assertEquals(expected.size, actual.size, "$actual")
    for ((e, a) in expected.zip(actual)) {
      for ((x, y) in e.zip(a)) assertEquals(x, y, TOLERANCE, "expected $expected but was $actual")
    }
  }

  @Test
  fun exampleVDiagramLaysSectionsFromTheFarEndWithKerfsAsGaps() {
    val diagram = diagram(v, PlanExamples.wal14)
    val strips = diagram.boxes.filter { !it.hatched }
    // Ids are the whole board's, so the maple strips take the numbers between.
    assertEquals(listOf("1", "5", "6", "7"), strips.map { it.label })
    assertTrue(strips.all { it.fill != null })
    // Section 1 ends at the 50" end, section 2 a kerf before it; 1/4" is jointed off the top.
    assertBoxes(
      listOf(
        listOf(27.0, 0.25, 23.0, 1.5625),
        listOf(27.0, 1.9375, 23.0, 1.5),
        listOf(27.0, 3.5625, 23.0, 1.5),
        listOf(3.875, 0.25, 23.0, 1.5),
      ),
      strips.map { onBoard(it) },
    )
    val leftover = diagram.boxes.filter { it.hatched }
    assertTrue(leftover.all { it.label == null && it.fill != null })
    assertBoxes(
      listOf(
        listOf(0.0, 0.0, 3.75, 6.25),
        listOf(27.0, 5.1875, 23.0, 1.0625),
        listOf(3.875, 1.875, 23.0, 4.375),
      ),
      leftover.map { onBoard(it) },
    )
  }

  @Test
  fun exampleVDiagramBoxesNeitherOverlapNorLeaveTheBoard() {
    val boxes = diagram(v, PlanExamples.wal14).let { d -> d.boxes.map { onBoard(it) } }
    for ((i, a) in boxes.withIndex()) {
      val (x, y, width, height) = a
      assertTrue(x >= -TOLERANCE && y >= -TOLERANCE, "$a")
      assertTrue(x + width <= 50 + TOLERANCE && y + height <= 6.25 + TOLERANCE, "$a")
      for (b in boxes.drop(i + 1)) {
        val apart =
          x + width <= b[0] + TOLERANCE ||
            b[0] + b[2] <= x + TOLERANCE ||
            y + height <= b[1] + TOLERANCE ||
            b[1] + b[3] <= y + TOLERANCE
        assertTrue(apart, "$a overlaps $b")
      }
    }
  }

  @Test
  fun exampleVDiagramMarksTheLabelCrosscutsAndSizes() {
    val diagram = diagram(v, PlanExamples.wal14)
    val text = diagram.elements.filterIsInstance<DiagramElement.Text>().single()
    assertEquals("WAL 14", text.text)
    assertEquals(MARGIN, text.x, TOLERANCE)
    assertTrue(text.y < diagram.boxes.minOf { it.y }, "$text")
    val cuts = diagram.elements.filterIsInstance<DiagramElement.Line>()
    assertTrue(cuts.all { it.dashed && it.x1 == it.x2 })
    assertEquals(listOf(26.9375, 3.8125), cuts.map { it.x1 - MARGIN })
    assertTrue(cuts.all { it.y2 - it.y1 == 6.25 }, "$cuts")
    val sizes = diagram.elements.filterIsInstance<DiagramElement.Dimension>()
    assertEquals(
      mapOf("23\"" to 2, "50\"" to 1, "6-1/4\"" to 1),
      sizes.groupingBy { it.label }.eachCount(),
    )
    assertEquals(
      listOf(27.0 to 50.0, 3.875 to 26.875),
      sizes.filter { it.label == "23\"" }.map { it.x1 - MARGIN to it.x2 - MARGIN },
    )
  }

  @Test
  fun aShorterStripIsDrawnAtItsOwnLength() {
    val piece = maple(inch(0, 3, 4), inch(3), inch(23))
    val strips =
      listOf(
        strip(0, inch(0, 3, 4), inch(1), inch(23)),
        strip(1, inch(0, 3, 4), inch(1), inch(18)),
      )
    val diagram = diagram(plan(strips, piece), piece)
    val short = diagram.boxes.single { it.label == "2" }
    assertBoxes(listOf(listOf(5.0, 1.125, 18.0, 1.0)), listOf(onBoard(short)))
    assertTrue(diagram.elements.none { it is DiagramElement.Line }, "a whole length is not cut")
    assertNotNull(diagram.boxes.singleOrNull { it.hatched })
  }
}
