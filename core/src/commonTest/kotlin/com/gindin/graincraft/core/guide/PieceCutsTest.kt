package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.packet.STAGE_PIXELS_PER_INCH
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PlacedStrip
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.PlanSection
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.leftoversOf
import com.gindin.graincraft.core.stock.stripLetters
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.wood.Rgb
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val TOLERANCE = 1e-9

/** The app draws a wide diagram no smaller than this. */
private const val SMALLEST_ON_SCREEN = 15.0

internal class PieceCutsTest : CutPieces() {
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
          Shape(corners.map { onBoard(it) }, e.label, e.hatched, e.fill, broken = false)
        }
        is DiagramElement.Polygon ->
          Shape(e.points.map { onBoard(it) }, e.label, e.hatched, e.fill, broken = true)
        else -> null
      }
    }

  /** A piece cut for a board whose strips are all unknown gives it nothing, but is still shown. */
  @Test
  fun aPieceThatGaveNoStripIsDrawnWhole() {
    val cut = PlannedPiece(PlanExamples.wal14, emptyList(), cut = true)
    val drawn = cuttingDiagram(cut, v.strips, woods, profile, fmt)
    assertEquals(listOf("50\" left", "50\" in all", "6-1/4\""), drawn.sizes.map { it.label })
    assertEquals(listOf("WAL 14"), drawn.shapes.mapNotNull { it.label })
    assertTrue(drawn.shapes.all { it.hatched })
    val whole = drawn.sizes[1]
    assertEquals(whole.x1 - MARGIN, drawn.shapes.minOf { it.left }, TOLERANCE)
    assertEquals(whole.x2 - MARGIN, drawn.shapes.maxOf { it.right }, TOLERANCE)
    assertTrue(drawn.elements.none { it is DiagramElement.Line && it.dashed })
  }

  /** A strip the board doesn't want now isn't among its strips, but the cut still knows it. */
  @Test
  fun aCutIsDrawnWithItsOwnStrips() {
    val strips = List(3) { strip(it, inch(0, 3, 4), inch(1), inch(if (it == 2) 12 else 18)) }
    val piece = maple(inch(0, 3, 4), inch(4), inch(30))
    val planned = plan(strips, piece).of(piece)
    val cut = planned.copy(cut = true, strips = strips)
    // The board now has another strip by the number of one of them, and nothing else of the three.
    val now = listOf(strips[2].copy(length = inch(16)))
    assertEquals(
      cuttingDiagram(planned, strips, woods, profile, fmt),
      cuttingDiagram(cut, now, woods, profile, fmt),
    )
    val left = Rack(listOf(piece)).leftoversOf(planned, profile)
    val steps = cuttingSteps(cut, now, left, profile, fmt)
    // All but to check the label on the end, which is for a cut that is still to make.
    val toMake = cuttingSteps(planned, strips, left, profile, fmt)
    assertEquals(toMake.filterNot { it.text.startsWith("Check that") }, steps)
    assertTrue(steps.any { it.text == "Cut strip C to 12\" long." }, "$steps")
  }

  private val Diagram.sizes
    get() = elements.filterIsInstance<DiagramElement.Dimension>()

  /** The board's upper edge, which the measured width, the last of the sizes, starts at. */
  private val Diagram.top
    get() = sizes.last().y1

  private fun Diagram.onBoard(p: Pair<Double, Double>) = p.first - MARGIN to p.second - top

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

  /** What is measured under the board, part by part, as drawn: where it starts and ends. */
  private fun Diagram.parts(): List<Pair<Double, Double>> =
    sizes.dropLast(2).map { it.x1 - MARGIN to it.x2 - MARGIN }

  private fun Shape.within(part: Pair<Double, Double>) =
    left >= part.first - TOLERANCE && right <= part.second + TOLERANCE

  /** Where the boxes [which] picks are across the board: the top and the height of each. */
  private fun Diagram.rows(part: Int, which: (Shape) -> Boolean): List<List<Double>> =
    shapes
      .filter { it.within(parts()[part]) && which(it) }
      .joined()
      .map { it.drop(1).filterIndexed { i, _ -> i != 1 } }

  private val strip: (Shape) -> Boolean = { it.fill != null && !it.hatched }
  private val leftover: (Shape) -> Boolean = { it.hatched }
  private val waste: (Shape) -> Boolean = { it.fill == null }

  @Test
  fun exampleVDiagramLaysSectionsInTheirOrderWithKerfsAsGaps() {
    val diagram = diagram(v, PlanExamples.wal14)
    assertEquals(listOf("A", "E", "F", "G"), diagram.shapes.filter(strip).mapNotNull { it.label })
    val (one, two, end) = diagram.parts()
    assertEquals(0.0, one.first, TOLERANCE)
    assertEquals(0.125, two.first - one.second, TOLERANCE)
    assertEquals(0.125, end.first - two.second, TOLERANCE)
    // 1/4" is jointed off the top of each section, and the end left over keeps it.
    assertBoxes(listOf(listOf(0.0, 0.25)), diagram.rows(0, waste))
    assertBoxes(
      listOf(listOf(0.25, 1.5), listOf(1.875, 1.5), listOf(3.5, 1.5)),
      diagram.rows(1, strip),
    )
    assertBoxes(listOf(listOf(5.125, 1.125)), diagram.rows(1, leftover))
    assertBoxes(listOf(listOf(0.0, 0.25)), diagram.rows(1, waste))
    assertBoxes(listOf(listOf(0.25, 1.5625)), diagram.rows(0, strip))
    assertBoxes(listOf(listOf(1.9375, 4.3125)), diagram.rows(0, leftover))
    assertBoxes(listOf(listOf(0.0, 6.25)), diagram.rows(2, leftover))
  }

  private fun Diagram.texts() = elements.filterIsInstance<DiagramElement.Text>()

  @Test
  fun theOwnersCherryBoardAsDrawn() {
    val diagram = PlanExamples.che3.let { diagram(it, it.only()) }
    assertEquals(
      listOf("23\"", "73-3/8\" left", "96-1/2\" in all", "11\""),
      diagram.sizes.map { it.label },
    )
    assertEquals(listOf("CHE 3"), diagram.texts().map { it.text })
    // The end left over keeps the label.
    val named = diagram.shapes.filter { it.hatched && it.label != null }
    assertEquals(listOf("CHE 3"), named.map { it.label })
    assertTrue(named.single().within(diagram.parts()[1]))
    assertBoxes(listOf(listOf(0.0, 0.25)), diagram.rows(0, waste))
  }

  @Test
  fun theOwnersWalnutBoardAsDrawn() {
    val diagram = PlanExamples.wal8.let { diagram(it, it.only()) }
    assertEquals(
      List(4) { "23\"" } + listOf("3\" left", "95-1/2\" in all", "5-1/2\""),
      diagram.sizes.map { it.label },
    )
    val (name, numbers) = diagram.texts().partition { it.y < diagram.top - 1 }
    assertEquals(listOf("WAL 8, sections 1 to 4"), name.map { it.text })
    assertEquals(listOf("1", "2", "3", "4"), numbers.map { it.text })
    assertPlaces(diagram.parts().take(4).map { it.first }, numbers.map { it.x - MARGIN })
    val letters =
      List(4) { i ->
        diagram.shapes.filter { strip(it) && it.within(diagram.parts()[i]) }.mapNotNull { it.label }
      }
    assertEquals(
      listOf(listOf("X", "Y", "Z"), listOf("AA", "AB", "AC"), listOf("AD", "AE", "A"), listOf("B")),
      letters,
    )
  }

  @Test
  fun theOwnersMapleBoardAsDrawn() {
    val diagram = PlanExamples.wideMap3.let { diagram(it, it.only()) }
    assertEquals(
      listOf("23\"", "23\"", "35-1/4\" left", "81-1/2\" in all", "10\""),
      diagram.sizes.map { it.label },
    )
    assertEquals(
      listOf("E", "F", "G", "H", "J", "K", "L", "N", "P", "Q"),
      diagram.shapes.filter(strip).mapNotNull { it.label },
    )
  }

  /** In every section, so that the letters read down one column at the end a strip is named by. */
  @Test
  fun everyStripsLetterIsAtItsLeftEnd() {
    for (pixelsPerInch in listOf(SMALLEST_ON_SCREEN, STAGE_PIXELS_PER_INCH)) {
      val measure = StageDiagramSvgBuilder.labelMeasure(pixelsPerInch)
      for (diagram in drawings) {
        val placed = place(diagram, measure)
        val moved = placed.labels.first().x - MARGIN
        for ((i, part) in diagram.parts().withIndex()) {
          val letters = diagram.shapes.filter { strip(it) && it.within(part) }.map { it.label }
          val labels = placed.labels.filter { it.fill != null && it.text in letters }
          assertEquals(letters.count { it != null }, labels.size, "part $i: $letters")
          for (label in labels) {
            assertEquals(part.first + measure.gap(), label.x - MARGIN - moved, TOLERANCE, "$label")
          }
        }
      }
    }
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
      PlanExamples.che3.let { diagram(it, it.only()) },
      PlanExamples.wal8.let { diagram(it, it.only()) },
      PlanExamples.wideMap3.let { diagram(it, it.only()) },
      shared,
    )

  /** The measured width stands beside a part that is still as wide as the board. */
  @Test
  fun theMeasuredWidthSpansTheOutlineNextToIt() {
    for (diagram in drawings) {
      val width = diagram.sizes.last()
      val last = diagram.shapes.filter { it.within(diagram.parts().last()) }
      assertTrue(width.x1 - MARGIN > last.maxOf { it.right })
      assertEquals(0.0, last.minOf { it.top }, TOLERANCE)
      assertEquals(width.y2 - width.y1, last.maxOf { it.bottom }, TOLERANCE)
    }
    for (plan in listOf(PlanExamples.che3, PlanExamples.wal8)) {
      val diagram = diagram(plan, plan.only())
      val width = diagram.sizes.last()
      val end = diagram.rows(diagram.parts().lastIndex, leftover)
      assertBoxes(listOf(listOf(0.0, width.y2 - width.y1)), end)
    }
  }

  /** Nothing is blank but the saw cuts, so no part looks narrower than the board. */
  @Test
  fun everySectionIsAsWideAsTheBoard() {
    for (diagram in drawings) {
      val height = diagram.sizes.last().let { it.y2 - it.y1 }
      for (part in diagram.parts()) {
        val shapes = diagram.shapes.filter { it.within(part) }
        assertEquals(0.0, shapes.minOf { it.top }, TOLERANCE)
        assertEquals(height, shapes.maxOf { it.bottom }, TOLERANCE)
        for (shape in shapes.filter { it.left == shapes.minOf { s -> s.left } }) {
          val right = shapes.filter { it.top == shape.top }.maxOf { it.right }
          assertEquals(part.second, right, TOLERANCE)
        }
      }
    }
  }

  /** The jointer takes 1/4" and the saw all but 1/32" of the rest, too little to be a piece. */
  @Test
  fun aSliverBesideTheLastRipIsWaste() {
    val piece =
      maple(inch(0, 3, 4), inch(2, 5, 32), inch(23)).let {
        it.copy(size = PlanExamples.rough(Nominal.FOUR_QUARTER, it.size.width, it.size.length))
      }
    val diagram =
      diagram(plan(listOf(strip(0, inch(0, 3, 4), inch(1, 3, 4), inch(23))), piece), piece)
    assertBoxes(listOf(listOf(0.0, 0.25), listOf(2.0, 0.15625)), diagram.rows(0, waste))
    assertTrue(diagram.shapes.none(leftover))
  }

  @Test
  fun aSliverOffTheEndIsWaste() {
    val sliver = inch(0, 1, 32)
    val piece = maple(inch(0, 3, 4), inch(2), inch(8) + profile.kerf + sliver)
    val strips = listOf(strip(0, inch(0, 3, 4), inch(1, 1, 2), inch(8)))
    val diagram = diagram(plan(strips, piece), piece)
    assertBoxes(
      listOf(listOf(8.125, 0.0, 0.03125, 2.0)),
      diagram.shapes.filter(waste).joined(),
    )
    assertEquals(listOf("8\"", "8-3/16\" in all", "2\""), diagram.sizes.map { it.label })
  }

  /** The end is still drawn and measured, but no label stays on it. */
  @Test
  fun anEndTooShortForALabelIsNotNamed() {
    fun end(left: Length): List<String?> {
      val piece = maple(inch(0, 3, 4), inch(2), inch(8) + profile.kerf + left)
      val strips = listOf(strip(0, inch(0, 3, 4), inch(1, 1, 2), inch(8)))
      val diagram = diagram(plan(strips, piece), piece)
      assertTrue(diagram.sizes.any { it.label == fmt.format(left) })
      return diagram.shapes
        .filter { leftover(it) && it.within(diagram.parts()[1]) }
        .map { it.label }
    }
    assertEquals(listOf<String?>("MAP 1"), end(inch(1)))
    assertEquals(listOf<String?>(null), end(inch(0, 15, 16)))
  }

  /** The two stretches are as long as each other, and only the further one is broken. */
  @Test
  fun aStripHalfAsLongAsItsSectionIsNotBroken() {
    val piece = maple(inch(0, 3, 4), inch(3), inch(40))
    val strips = listOf(24, 12).mapIndexed { i, l -> strip(i, inch(0, 3, 4), inch(1), inch(l)) }
    val (long, short) =
      listOf("A", "B").map { letter ->
        diagram(oneSection(strips, piece), piece).shapes.single { it.label == letter }
      }
    assertTrue(long.broken && !short.broken)
  }

  /** All of the strips side by side in a section as long as the first. */
  private fun oneSection(strips: List<StripNeed>, piece: StockPiece): LumberPlan {
    val cuts = strips.map { PlacedStrip(it.id, it.width, it.height) }
    val section = PlanSection(strips.first().length, cuts)
    return LumberPlan(strips, listOf(PlannedPiece(piece, listOf(section))), emptyList())
  }

  /** One strip from each of several sections of a piece with [left] over. */
  private fun sections(lengths: List<Int>, left: Length = Length.ZERO): Diagram {
    val strips = lengths.mapIndexed { i, l -> strip(i, inch(0, 3, 4), inch(2), inch(l)) }
    val sections = strips.map {
      PlanSection(it.length, listOf(PlacedStrip(it.id, it.width, it.height)))
    }
    val kerfs = profile.kerf * if (left > Length.ZERO) lengths.size else lengths.size - 1
    val piece = maple(inch(0, 3, 4), inch(4), inch(lengths.sum()) + kerfs + left)
    return diagram(LumberPlan(strips, listOf(PlannedPiece(piece, sections)), emptyList()), piece)
  }

  private fun Diagram.drawnLengths() = parts().map { (from, to) -> to - from }

  @Test
  fun aLongerStretchIsDrawnLonger() {
    for (left in listOf(24, 30, 48, 73)) {
      for (count in 1..8) {
        val drawn = sections(List(count) { 23 }, inch(left)).drawnLengths()
        assertTrue(drawn.last() > drawn.first(), "$left left by $count sections: $drawn")
      }
    }
    val cherry = PlanExamples.che3.let { diagram(it, it.only()) }.drawnLengths()
    assertTrue(cherry[1] > cherry[0] * 1.15, "$cherry")
    val mixed = sections(listOf(23, 18, 12, 9, 4), inch(30)).drawnLengths()
    assertEquals(mixed.sortedDescending(), mixed.takeLast(1) + mixed.dropLast(1))
  }

  /** Ends of short strips in a section don't let it be drawn longer than the longer end left. */
  @Test
  fun aSectionOfShortStripsIsNotDrawnLongerThanALongerEnd() {
    val piece = maple(inch(0, 3, 4), inch(6), inch(54))
    val strips =
      listOf(23, 18, 9, 4).mapIndexed { i, l -> strip(i, inch(0, 3, 4), inch(1), inch(l)) }
    val (section, end) = diagram(oneSection(strips, piece), piece).drawnLengths()
    assertTrue(end > section, "$section and $end")
  }

  /** Nothing else says that a 3" end is the short one, beside sections that are drawn cut short. */
  @Test
  fun aShortEndIsDrawnShorterThanTheSectionsAndWhole() {
    val diagram = sections(List(4) { 23 }, inch(3))
    val lengths = diagram.drawnLengths()
    assertTrue(lengths.last() in 2.1..2.5, "$lengths")
    assertTrue(lengths.dropLast(1).all { it > 1.25 * lengths.last() }, "$lengths")
    val start = diagram.sizes[lengths.lastIndex].x1
    val breaks = diagram.elements.filterIsInstance<DiagramElement.Line>().filter { !it.dashed }
    assertTrue(breaks.isNotEmpty() && breaks.all { it.x1 < start && it.x2 < start })
  }

  /** Hatched and named, a short end is still what is left when it has no room to say so. */
  @Test
  fun anEndWithoutRoomSaysOnlyItsLength() {
    fun said(end: Length) = sections(List(4) { 23 }, end).sizes[4].label
    assertEquals("3\" left", said(inch(3)))
    assertEquals("5-1/2\"", said(inch(5, 1, 2)))
    assertEquals("1-15/16\"", said(inch(1, 15, 16)))
  }

  /** An end longer than a section never looks shorter than it. */
  @Test
  fun anEndLongerThanASectionIsDrawnLonger() {
    val (section, _, _, _, end) =
      sections(listOf(4, 23, 23, 23), inch(5)).sizes.map { it.x2 - it.x1 }
    assertTrue(end > section, "$section and $end")
  }

  /** With its measured width beside it, a phone shows all of it. */
  @Test
  fun aDrawingOfALongBoardIsAtMost20InchesWide() {
    for (diagram in drawings + (1..4).map { n -> sections(List(n) { 23 }, inch(3)) }) {
      assertTrue(diagram.width <= 19.7, "${diagram.sizes.last().label}: ${diagram.width}")
    }
  }

  /** Where so many don't fit, the letters stay readable and the drawing scrolls. */
  @Test
  fun aSectionIsNeverDrawnUnderThreeInches() {
    val drawn = sections(List(12) { 7 }, inch(5)).drawnLengths()
    assertTrue(drawn.dropLast(1).all { it >= 3.0 }, "$drawn")
    assertTrue(drawn.sum() > 16.3)
    assertEquals(2.0, sections(List(12) { 7 }, inch(2)).drawnLengths().last(), TOLERANCE)
  }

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
        // Between the edges, where a strip may touch what was jointed off.
        val y = size.second * (step + 0.37) / 201
        val row = shapes.mapNotNull { it.across(y) }.sortedBy { it.first }
        for ((a, b) in row.zipWithNext()) assertTrue(a.second <= b.first + TOLERANCE, "$a $b")
      }
    }
  }

  @Test
  fun aBreakMarkCrossesTheWholeWidthAndLeavesAGapInEveryBox() {
    val diagram = diagram(w, PlanExamples.wal14)
    val top = diagram.top
    assertEquals(2, diagram.breaks.size)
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
      // The piece's name goes beside the end left over where that is short, so it is not looked at.
      val letters = placed.labels.filter { it.fill != null && " " !in it.text }
      assertEquals(
        diagram.shapes.filter(strip).mapNotNull { it.label }.sorted(),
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
    assertEquals(strips.map { stripLetters(it.id) }.toSet(), inside.toSet() - "MAP 1")
    assertTrue("AD" in inside, "$inside")
  }

  @Test
  fun exampleVDiagramMarksTheLabelCrosscutsAndSizes() {
    val diagram = diagram(v, PlanExamples.wal14)
    val name = diagram.texts().first()
    assertEquals("WAL 14, sections 1 and 2", name.text)
    assertEquals(MARGIN, name.x, TOLERANCE)
    val cuts = diagram.lines.filter { it.dashed }
    assertTrue(cuts.all { it.x1 == it.x2 }, "$cuts")
    assertPlaces(listOf(6.25, 6.25), cuts.map { it.y2 - it.y1 })
    val (one, two, end) = diagram.parts()
    assertPlaces(
      listOf((one.second + two.first) / 2, (two.second + end.first) / 2),
      cuts.map { it.x1 - MARGIN },
    )
    assertEquals(
      listOf("23\"", "23\"", "3-3/4\" left", "50\" in all", "6-1/4\""),
      diagram.sizes.map { it.label },
    )
    val whole = diagram.dimensions("50\" in all").single()
    assertPlaces(listOf(one.first, end.second), whole.toList())
  }

  /** The section's break is where only the longest strip reaches, so the others stay whole. */
  @Test
  fun shorterStripsStillEndInTheirOrder() {
    val strips = shared.shapes.filter(strip).joined()
    val (section, _) = shared.parts()
    assertPlaces(List(3) { section.first }, strips.map { it[0] })
    val ends = strips.map { it[0] + it[2] }
    assertEquals(section.second, ends[0], TOLERANCE)
    assertTrue(ends[0] > ends[1] + 1 && ends[1] > ends[2] + 1 && ends[2] > 1, "$ends")
    assertEquals(listOf("A", "B", "C"), shared.shapes.filter(strip).mapNotNull { it.label })
    assertEquals(1, shared.breaks.count { it < section.second })
  }

  @Test
  fun aShortPieceIsDrawnToScale() {
    val piece = maple(inch(0, 3, 4), inch(3), inch(11))
    val strips =
      listOf(
        strip(0, inch(0, 3, 4), inch(1, 1, 4), inch(8)),
        strip(1, inch(0, 3, 4), inch(1, 1, 4), inch(6)),
      )
    val diagram = diagram(plan(strips, piece), piece)
    assertBoxes(
      listOf(listOf(0.0, 0.0, 8.0, 1.25), listOf(0.0, 1.375, 6.0, 1.25)),
      diagram.shapes.filter(strip).joined(),
    )
    // The end of the shorter strip is lost.
    assertBoxes(listOf(listOf(6.0, 1.375, 2.0, 1.25)), diagram.shapes.filter(waste).joined())
    assertTrue(diagram.shapes.none { it.broken })
    assertEquals(emptyList(), diagram.breaks)
    assertPlaces(listOf(8.0625), diagram.lines.map { it.x1 - MARGIN })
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
      assertEquals(drawn.drawnLengths().single(), box[2], TOLERANCE)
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
