package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.packet.STAGE_PIXELS_PER_INCH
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
import com.gindin.graincraft.core.stock.stripLetters
import com.gindin.graincraft.core.stock.walnutOf
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.wood.Rgb
import com.gindin.graincraft.core.wood.Woods
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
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
  fun thinnerStripsSharingARipWithAThickOneArePlanedByLetter() {
    val rip = inch(1, 5, 16)
    assertEquals(
      listOf("Rip 3 strips 1-5/16\" wide.", "Plane strips B and C to 3/4\" thick."),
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
        "Plane strip B to 3/4\" thick.",
        "Plane strip C to 1/2\" thick.",
      ),
      stepsFromOneInch(
        strip(0, inch(1), inch(2), inch(23)),
        strip(1, inch(0, 3, 4), inch(2), inch(23)),
        strip(2, inch(0, 1, 2), inch(2), inch(23)),
      ),
    )
  }

  @Test
  fun aShorterStripAmongDifferentRipsIsCutByLetter() {
    assertEquals(
      listOf(
        "Rip 1 strip 2\" wide and 2 strips 1\" wide.",
        "Cut strips B and C to 18\" long.",
      ),
      stepsFromOneInch(
        strip(0, inch(1), inch(2), inch(23)),
        strip(1, inch(1), inch(1), inch(18)),
        strip(2, inch(1), inch(1), inch(18)),
      ),
    )
  }

  @Test
  fun aShorterStripOfAnotherThicknessIsCutByLetter() {
    assertEquals(
      listOf(
        "Rip 2 strips 1\" wide.",
        "Plane strip B to 3/4\" thick.",
        "Cut strip B to 18\" long.",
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

  /** A box, or one side of a box that a break mark splits, from the board's top-left corner. */
  private class Shape(
    val points: List<Pair<Double, Double>>,
    val label: String?,
    val hatched: Boolean,
    val fill: Rgb?,
    val broken: Boolean,
  ) {
    val left = points.minOf { it.first }
    val right = points.maxOf { it.first }
    val top = points.minOf { it.second }
    val bottom = points.maxOf { it.second }

    fun continues(last: Shape) = broken && last.broken && (last.top == top && last.left < left)

    /** Where the shape starts and ends at height [y]. */
    fun across(y: Double): Pair<Double, Double>? {
      val xs =
        (points + points.first()).zipWithNext().mapNotNull { (a, b) ->
          val low = minOf(a.second, b.second)
          val high = maxOf(a.second, b.second)
          if (y < low || y > high || low == high) null
          else a.first + (b.first - a.first) * (y - a.second) / (b.second - a.second)
        }
      return if (xs.isEmpty()) null else xs.min() to xs.max()
    }
  }

  private val Diagram.shapes: List<Shape>
    get() = elements.mapNotNull { e ->
      when (e) {
        is DiagramElement.Box -> {
          val corners =
            listOf(e.x to e.y, e.x + e.w to e.y, e.x + e.w to e.y + e.h, e.x to e.y + e.h)
          Shape(corners.map(::onBoard), e.label, e.hatched, e.fill, broken = false)
        }
        is DiagramElement.Polygon ->
          Shape(e.points.map(::onBoard), e.label, e.hatched, e.fill, broken = true)
        else -> null
      }
    }

  private fun onBoard(p: Pair<Double, Double>) =
    p.first - MARGIN to p.second - MARGIN - LABEL_HEIGHT

  /**
   * Every whole box as `x, y, w, h`, its broken sides joined again: sides follow one another in the
   * drawing at one height.
   */
  private fun List<Shape>.joined(): List<List<Double>> =
    fold(emptyList<List<Shape>>()) { rows, shape ->
        val last = rows.lastOrNull()?.last()
        if (last != null && shape.continues(last)) rows.dropLast(1) + listOf(rows.last() + shape)
        else rows + listOf(listOf(shape))
      }
      .map { row ->
        val left = row.first().left
        listOf(left, row.first().top, row.last().right - left, row.first().bottom - row.first().top)
      }

  private val Diagram.lines
    get() = elements.filterIsInstance<DiagramElement.Line>()

  /** The middles of the break marks: their lines are the only ones not dashed. */
  private val Diagram.breaks: List<Double>
    get() {
      val xs = lines.filter { !it.dashed }.flatMap { listOf(it.x1, it.x2) }.sorted()
      return xs
        .fold(emptyList<List<Double>>()) { groups, x ->
          if (groups.isNotEmpty() && x - groups.last().last() < 1)
            groups.dropLast(1) + listOf(groups.last() + x)
          else groups + listOf(listOf(x))
        }
        .map { (it.first() + it.last()) / 2 - MARGIN }
    }

  private fun Diagram.dimensions(label: String) =
    elements
      .filterIsInstance<DiagramElement.Dimension>()
      .filter { it.label == label }
      .map { it.x1 - MARGIN to it.x2 - MARGIN }

  private fun assertPlaces(expected: List<Double>, actual: List<Double>) {
    assertEquals(expected.size, actual.size, "$actual")
    for ((e, a) in expected.zip(actual)) assertEquals(e, a, TOLERANCE, "$expected but $actual")
  }

  private fun assertBoxes(expected: List<List<Double>>, actual: List<List<Double>>) {
    assertEquals(expected.size, actual.size, "$actual")
    for ((e, a) in expected.zip(actual)) {
      for ((x, y) in e.zip(a)) assertEquals(x, y, TOLERANCE, "expected $expected but was $actual")
    }
  }

  /**
   * The leftover end, 3-3/4" long, and the kerfs are to length; each 23" section is drawn 6" long.
   */
  @Test
  fun exampleVDiagramLaysSectionsFromTheFarEndWithKerfsAsGaps() {
    val diagram = diagram(v, PlanExamples.wal14)
    val strips = diagram.shapes.filter { !it.hatched }
    // Ids are the whole board's, so the maple strips take the letters between.
    assertEquals(listOf("A", "E", "F", "G"), strips.mapNotNull { it.label })
    assertTrue(strips.all { it.fill != null })
    // Section 1 ends at the far end, section 2 a kerf before it; 1/4" is jointed off the top.
    assertBoxes(
      listOf(
        listOf(10.0, 0.25, 6.0, 1.5625),
        listOf(10.0, 1.9375, 6.0, 1.5),
        listOf(10.0, 3.5625, 6.0, 1.5),
        listOf(3.875, 0.25, 6.0, 1.5),
      ),
      strips.joined(),
    )
    val leftover = diagram.shapes.filter { it.hatched }
    assertTrue(leftover.all { it.label == null && it.fill != null })
    assertBoxes(
      listOf(
        listOf(0.0, 0.0, 3.75, 6.25),
        listOf(10.0, 5.1875, 6.0, 1.0625),
        listOf(3.875, 1.875, 6.0, 4.375),
      ),
      leftover.joined(),
    )
    assertPlaces(listOf(6.875, 13.0), diagram.breaks)
  }

  @Test
  fun exampleWDiagramBreaksItsLeftoverAndItsStrips() {
    val diagram = diagram(w, PlanExamples.wal14)
    // The end left over is 26-7/8" and the section 23", with a kerf between them.
    assertPlaces(listOf(3.0, 9.125), diagram.breaks)
    val (leftover, strips) = diagram.shapes.partition { it.hatched }
    assertEquals(listOf(6.0, 12.125), leftover.joined().map { it[0] + it[2] })
    assertBoxes(
      listOf(
        listOf(6.125, 0.25, 6.0, 1.5),
        listOf(6.125, 1.875, 6.0, 1.5),
        listOf(6.125, 3.5, 6.0, 1.5),
      ),
      strips.joined(),
    )
    assertEquals(listOf("E", "F", "G"), strips.mapNotNull { it.label })
  }

  private val shared =
    maple(inch(0, 3, 4), inch(4), inch(40)).let { piece ->
      val strips =
        listOf(
          strip(0, inch(0, 3, 4), inch(1), inch(23)),
          strip(1, inch(0, 3, 4), inch(1), inch(18)),
          strip(2, inch(0, 3, 4), inch(1), inch(9)),
        )
      diagram(plan(strips, piece), piece)
    }

  private val drawings =
    listOf(
      diagram(v, PlanExamples.wal14),
      diagram(w, PlanExamples.wal14),
      diagram(w, PlanExamples.wal9),
      shared,
    )

  @Test
  fun nothingInADrawingOverlapsOrLeavesTheBoard() {
    for (diagram in drawings) {
      val shapes = diagram.shapes
      val size =
        diagram.elements.filterIsInstance<DiagramElement.Dimension>().takeLast(2).let { (l, w) ->
          l.x2 - l.x1 to w.y2 - w.y1
        }
      for (shape in shapes) {
        assertTrue(shape.left >= -TOLERANCE && shape.right <= size.first + TOLERANCE)
        assertTrue(shape.top >= -TOLERANCE && shape.bottom <= size.second + TOLERANCE)
      }
      for (step in 0..200) {
        val row = shapes.mapNotNull { it.across(size.second * step / 200) }.sortedBy { it.first }
        for ((a, b) in row.zipWithNext()) assertTrue(a.second <= b.first + TOLERANCE, "$a $b")
      }
    }
  }

  @Test
  fun aBreakMarkCrossesTheWholeWidthAndLeavesAGapInEveryBox() {
    val diagram = diagram(w, PlanExamples.wal14)
    val top = MARGIN + LABEL_HEIGHT
    for (middle in diagram.breaks) {
      val mark =
        diagram.lines.filter {
          !it.dashed && abs((it.x1 + it.x2) / 2 - MARGIN - middle) < 1
        }
      // Two lines from edge to edge.
      assertEquals(2 * 6.25, mark.sumOf { it.y2 - it.y1 }, TOLERANCE)
      assertEquals(top, mark.minOf { it.y1 }, TOLERANCE)
      assertEquals(top + 6.25, mark.maxOf { it.y2 }, TOLERANCE)
      // Not upright, as a crosscut and a strip's end are.
      assertTrue(mark.all { it.x1 != it.x2 })
      for (step in 1 until 100) {
        val y = 6.25 * step / 100
        for (shape in diagram.shapes) {
          val (left, right) = shape.across(y) ?: continue
          assertTrue(right < middle || left > middle, "$left..$right crosses $middle at $y")
        }
      }
    }
  }

  @Test
  fun aLetterIsClearOfTheBreak() {
    for (diagram in drawings) {
      val placed = place(diagram, StageDiagramSvgBuilder.labelMeasure(STAGE_PIXELS_PER_INCH))
      val marks = placed.shapes.filterIsInstance<DiagramElement.Line>().filter { !it.dashed }
      // A letter the mark crossed would be moved off its strip.
      val letters = placed.labels.filter { it.fill != null }
      assertEquals(
        diagram.shapes.mapNotNull { it.label }.sorted(),
        letters.map { it.text }.sorted(),
      )
      for (label in letters) {
        for (line in marks) {
          val clear =
            label.x + label.width < minOf(line.x1, line.x2) || label.x > maxOf(line.x1, line.x2)
          assertTrue(clear, "$label $line")
        }
      }
    }
  }

  /** 30 narrow strips, the last four past Z, in the two sections of a piece as long as both. */
  @Test
  fun twoLettersFitInsideTheirStrip() {
    val piece = maple(inch(0, 3, 4), inch(10), inch(40))
    val strips = List(30) { strip(it, inch(0, 3, 4), inch(0, 1, 2), inch(18)) }
    val diagram = diagram(plan(strips, piece), piece)
    val placed = place(diagram, StageDiagramSvgBuilder.labelMeasure(STAGE_PIXELS_PER_INCH))
    val inside = placed.labels.filter { it.fill != null && it.leader == null }.map { it.text }
    assertEquals(strips.map { stripLetters(it.id) }.toSet(), inside.toSet())
    assertTrue("AD" in inside, "$inside")
  }

  @Test
  fun exampleVDiagramMarksTheLabelCrosscutsAndSizes() {
    val diagram = diagram(v, PlanExamples.wal14)
    val text = diagram.elements.filterIsInstance<DiagramElement.Text>().single()
    assertEquals("WAL 14", text.text)
    assertEquals(MARGIN, text.x, TOLERANCE)
    assertTrue(text.y < MARGIN + LABEL_HEIGHT, "$text")
    val cuts = diagram.lines.filter { it.dashed }
    assertTrue(cuts.all { it.x1 == it.x2 })
    assertPlaces(listOf(9.9375, 3.8125), cuts.map { it.x1 - MARGIN })
    assertTrue(cuts.all { it.y2 - it.y1 == 6.25 }, "$cuts")
    val sizes = diagram.elements.filterIsInstance<DiagramElement.Dimension>()
    assertEquals(
      mapOf("23\"" to 2, "50\"" to 1, "6-1/4\"" to 1),
      sizes.groupingBy { it.label }.eachCount(),
    )
    val sections = diagram.dimensions("23\"")
    assertPlaces(listOf(10.0, 3.875), sections.map { it.first })
    assertPlaces(listOf(16.0, 9.875), sections.map { it.second })
    assertPlaces(listOf(0.0, 16.0), diagram.dimensions("50\"").single().toList())
  }

  /** The strips' ends are 5" and 9" apart, so one stretch is to length and the next is not. */
  @Test
  fun shorterStripsStillEndInTheirOrder() {
    val strips = shared.shapes.filter { !it.hatched }
    val joined = strips.joined()
    // 17" left over with the kerf, then 5" to the 18" strip, 9" to the 9" one, and its 9".
    assertPlaces(listOf(6.125, 11.125, 17.125), joined.map { it[0] })
    assertPlaces(List(3) { 23.125 }, joined.map { it[0] + it[2] })
    assertPlaces(listOf(3.0, 14.125, 20.125), shared.breaks)
    assertEquals(listOf("A", "B", "C"), strips.mapNotNull { it.label })
    assertPlaces(listOf(6.125, 23.125), shared.dimensions("23\"").single().toList())
    assertPlaces(listOf(0.0, 23.125), shared.dimensions("40\"").single().toList())
  }

  @Test
  fun aPieceWithNoStretchOverSixInchesIsDrawnToScale() {
    val piece = maple(inch(0, 3, 4), inch(3), inch(11))
    val strips =
      listOf(
        strip(0, inch(0, 3, 4), inch(1, 1, 4), inch(8)),
        strip(1, inch(0, 3, 4), inch(1, 1, 4), inch(6)),
      )
    val diagram = diagram(plan(strips, piece), piece)
    assertBoxes(
      listOf(listOf(3.0, 0.0, 8.0, 1.25), listOf(5.0, 1.375, 6.0, 1.25)),
      diagram.shapes.filter { !it.hatched }.joined(),
    )
    assertTrue(diagram.shapes.none { it.broken })
    assertEquals(emptyList(), diagram.breaks)
    assertPlaces(listOf(2.9375), diagram.lines.map { it.x1 - MARGIN })
  }

  /**
   * How much taller the board is drawn than it is wide, for three strips [rip] wide. The strips,
   * the kerfs and the offcut are all that much taller too, and lengths are not.
   */
  private fun stretch(rip: Length, width: Length): Double {
    val piece = maple(inch(0, 3, 4), width, inch(23))
    val planned = plan(List(3) { strip(it, inch(0, 3, 4), rip, inch(23)) }, piece)
    val drawn = diagram(planned, piece)
    val board = drawn.elements.filterIsInstance<DiagramElement.Dimension>().last()
    assertEquals(fmt.format(width), board.label)
    val strips = List(3) { (rip + profile.kerf) * it to rip }
    val offcut = (rip + profile.kerf) * 3 to width - (rip + profile.kerf) * 3
    val boxes = drawn.shapes.joined()
    val places = strips + offcut
    assertEquals(places.size, boxes.size)
    val factor = (board.y2 - board.y1) / width.inches
    for ((box, place) in boxes.zip(places)) {
      assertEquals(place.first.inches * factor, box[1], TOLERANCE)
      assertEquals(place.second.inches * factor, box[3], TOLERANCE)
      assertEquals(6.0, box[2], TOLERANCE)
    }
    return factor
  }

  @Test
  fun narrowStripsAreStretchedInProportion() {
    // A letter needs 1.1", and 0.22" more to the next one, which these strips' kerfs give.
    assertEquals(2.2, stretch(inch(0, 1, 2), inch(2)), TOLERANCE)
    // 1" strips and 1/8" kerfs give the next letter too little, so they decide.
    assertEquals(1.32 / 1.125, stretch(inch(1), inch(4)), TOLERANCE)
  }

  @Test
  fun wideStripsAreNotStretched() {
    assertEquals(1.0, stretch(inch(1, 1, 4), inch(5)), TOLERANCE)
  }

  @Test
  fun theThinnestStripsAreStretchedFourTimesAtMost() {
    assertEquals(4.0, stretch(inch(0, 1, 8), inch(1)), TOLERANCE)
  }

  @Test
  fun aWholeLengthIsNotCut() {
    val piece = maple(inch(0, 3, 4), inch(3), inch(23))
    val strips =
      listOf(
        strip(0, inch(0, 3, 4), inch(1), inch(23)),
        strip(1, inch(0, 3, 4), inch(1), inch(18)),
      )
    val diagram = diagram(plan(strips, piece), piece)
    assertTrue(diagram.lines.none { it.dashed })
    assertEquals(1, diagram.shapes.filter { it.hatched }.joined().size)
  }
}
