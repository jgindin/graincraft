package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.packet.STAGE_PIXELS_PER_INCH
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.walnutOf
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.wood.Rgb
import com.gindin.graincraft.core.wood.Woods
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LabelPlacerTest {
  private val svgMeasure = StageDiagramSvgBuilder.labelMeasure(STAGE_PIXELS_PER_INCH)
  private val walnut = Rgb.hex("#5C4033")

  /** Every label measures `w × h` whatever its text. */
  private fun fixed(w: Double, h: Double) = LabelMeasure { w to h }

  private fun stages(design: BoardDesign): List<Stage> {
    val result = DesignCompiler.compile(design, Woods(emptyList()), ShopProfile(), Examples.fmt)
    assertTrue(result is CompileResult.Ok, "expected Ok but was $result")
    return result.compiled.stages
  }

  private val examples =
    listOf(
      Examples.a,
      Examples.b,
      Examples.c,
      Examples.d,
      Examples.e,
      Examples.e2,
      Examples.f,
      Examples.g,
      Examples.h,
    )

  private fun PlacedLabel.overlaps(x: Double, y: Double, w: Double, h: Double) =
    this.x < x + w - TOLERANCE &&
      x < this.x + width - TOLERANCE &&
      this.y < y + h - TOLERANCE &&
      y < this.y + height - TOLERANCE

  private fun PlacedLabel.overlaps(o: PlacedLabel) = overlaps(o.x, o.y, o.width, o.height)

  private fun labelOf(e: DiagramElement): String? =
    when (e) {
      is DiagramElement.Box -> e.label
      is DiagramElement.Polygon -> e.label
      is DiagramElement.Text -> e.text
      is DiagramElement.Dimension -> e.label
      is DiagramElement.Arc,
      is DiagramElement.Line -> null
    }

  /** An element's extent as x, y, w, h: a text's is its anchor point. */
  private fun extent(e: DiagramElement): List<Double> {
    val points =
      when (e) {
        is DiagramElement.Box -> listOf(e.x to e.y, e.x + e.w to e.y + e.h)
        is DiagramElement.Arc -> listOf(e.x to e.y, e.x + e.w to e.y + e.h)
        is DiagramElement.Polygon -> e.points
        is DiagramElement.Text -> listOf(e.x to e.y)
        is DiagramElement.Dimension -> listOf(e.x1 to e.y1, e.x2 to e.y2)
        is DiagramElement.Line -> listOf(e.x1 to e.y1, e.x2 to e.y2)
      }
    val xs = points.map { it.first }
    val ys = points.map { it.second }
    return listOf(xs.min(), ys.min(), xs.max() - xs.min(), ys.max() - ys.min())
  }

  private fun isFilled(e: DiagramElement) =
    (e is DiagramElement.Box && e.fill != null) || (e is DiagramElement.Polygon && e.fill != null)

  /** How far apart the label and the box `x, y, w, h` are; 0 when they touch or overlap. */
  private fun PlacedLabel.distanceTo(box: List<Double>): Double {
    val (x, y, w) = box
    val h = box[3]
    val dx = maxOf(0.0, x - (this.x + width), this.x - (x + w))
    val dy = maxOf(0.0, y - (this.y + height), this.y - (y + h))
    return sqrt(dx * dx + dy * dy)
  }

  /** Whether the segment from [a] to [b] passes through the inside of the box `x, y, w, h`. */
  private fun crosses(
    a: Pair<Double, Double>,
    b: Pair<Double, Double>,
    box: List<Double>,
  ): Boolean {
    val (x, y, w) = box
    val h = box[3]
    var enter = 0.0
    var leave = 1.0
    val dx = b.first - a.first
    val dy = b.second - a.second
    val sides =
      listOf(
        -dx to a.first - x - TOLERANCE,
        dx to x + w - TOLERANCE - a.first,
        -dy to a.second - y - TOLERANCE,
        dy to y + h - TOLERANCE - a.second,
      )
    for ((p, q) in sides) {
      when {
        p == 0.0 -> if (q < 0) return false
        p < 0 -> enter = maxOf(enter, q / p)
        else -> leave = minOf(leave, q / p)
      }
    }
    return enter < leave
  }

  private fun grown(box: List<Double>, by: Double) =
    listOf(box[0] - by, box[1] - by, box[2] + 2 * by, box[3] + 2 * by)

  /** [a] keeps off [e], which is not its own, and its leader crosses [e] if [e] is no piece. */
  private fun assertClearOf(e: DiagramElement, a: PlacedLabel, what: String, m: LabelMeasure) {
    val box =
      when {
        isFilled(e) -> extent(e)
        e is DiagramElement.Dimension -> grown(extent(e), m.tick())
        e is DiagramElement.Line -> extent(e)
        else -> return
      }
    assertFalse(a.overlaps(box[0], box[1], box[2], box[3]), "$what: '${a.text}' on $e")
    val crossed =
      isFilled(e) && a.leader.orEmpty().zipWithNext().any { (p, q) -> crosses(p, q, box) }
    assertFalse(crossed, "$what: the leader of '${a.text}' crosses $e")
  }

  /**
   * Every label is one of the diagram's, in element order, and keeps half a gap from every other
   * label; it overlaps no filled shape, line or dimension (with its ticks) but the one it names;
   * its leader crosses no filled shape but its own; and it is on the page, with a leader when it is
   * far from what it names. Shapes are read from the placed diagram, which may have moved them.
   */
  private fun assertApart(diagram: Diagram, placed: PlacedDiagram, what: String, m: LabelMeasure) {
    val gap = m.gap()
    assertEquals(diagram.elements.mapNotNull(::labelOf), placed.labels.map { it.text }, what)
    for ((i, a) in placed.labels.withIndex()) {
      for (b in placed.labels.drop(i + 1)) {
        val room = grown(listOf(b.x, b.y, b.width, b.height), gap / 2 - 1e-6)
        assertFalse(
          a.overlaps(room[0], room[1], room[2], room[3]),
          "$what: '${a.text}' by '${b.text}'",
        )
      }
      for ((j, e) in placed.shapes.withIndex()) {
        if (j != a.owner) assertClearOf(e, a, what, m)
      }
      a.owner?.let { owner ->
        val far = a.distanceTo(extent(placed.shapes[owner])) > a.height + gap + TOLERANCE
        assertTrue(!far || a.leader != null, "$what: '${a.text}' is far from its element unled")
      }
      assertTrue(a.x >= -TOLERANCE && a.y >= -TOLERANCE, "$what: '${a.text}' is off the page")
      assertTrue(a.x + a.width <= placed.width + TOLERANCE, "$what: '${a.text}' is past the right")
      assertTrue(a.y + a.height <= placed.height + TOLERANCE, "$what: '${a.text}' is past the foot")
    }
  }

  @Test
  fun noOverlapInAnyExampleDiagram() {
    var diagrams = 0
    for (design in examples) {
      for (stage in stages(design)) {
        val diagram = stage.diagram ?: continue
        diagrams++
        val placed = place(diagram, svgMeasure)
        val what = "${design.name} stage ${stage.number} ${stage.title}"
        assertApart(diagram, placed, what, svgMeasure)
      }
    }
    assertTrue(diagrams > examples.size, "only $diagrams diagrams")
  }

  /** At the packet's scale and at the smallest the app draws at, where labels are largest. */
  @Test
  fun noOverlapInACuttingDiagram() {
    val profile = ShopProfile()
    val strips = walnutOf(Examples.a)
    val plans =
      listOf(listOf(PlanExamples.wal14), listOf(PlanExamples.wal14, PlanExamples.wal9)).map {
        planLumber(strips, it, profile)
      } + PlanExamples.che3 + PlanExamples.wal8 + PlanExamples.wideMap3
    var diagrams = 0
    for (plan in plans) {
      for (planned in plan.pieces) {
        val diagram =
          cuttingDiagram(planned, plan.strips, Woods(emptyList()), profile, Examples.fmt)
        diagrams++
        for (ppi in listOf(STAGE_PIXELS_PER_INCH, SCREEN_PIXELS_PER_INCH)) {
          val measure = StageDiagramSvgBuilder.labelMeasure(ppi)
          val what = "${planned.piece.label} at $ppi"
          val placed = place(diagram, measure)
          assertApart(diagram, placed, what, measure)
          assertLabelsUnderTheirLines(placed, what)
        }
      }
    }
    assertEquals(6, diagrams)
  }

  /** Two rows of measurements under a board read as two rows only if each label keeps its side. */
  private fun assertLabelsUnderTheirLines(placed: PlacedDiagram, what: String) {
    for (label in placed.labels) {
      val line = label.owner?.let { placed.shapes[it] } as? DiagramElement.Dimension ?: continue
      if (line.y1 == line.y2) assertTrue(label.y > line.y1, "$what: $label")
    }
  }

  /**
   * Strips cut from a piece [length] inches long, three to a section across all of its width but a
   * little.
   */
  private class Narrow(val rip: Length, val strips: Int, val each: Int, val length: Int) {
    val what = "$strips strips $rip wide and $each long from $length inches"

    fun diagram(sections: Int): Diagram {
      val profile = ShopProfile()
      val thickness = Length.inches(0, 3, 4)
      val part = PartOrientation.EDGE_ON
      val needs =
        List(strips) {
          StripNeed(it, "hard-maple", thickness, rip, Length.inches(each), part, listOf("1"))
        }
      val width = rip * 3 + Length.inches(0, 1, 2)
      val size = PlanExamples.surfaced(thickness, width, Length.inches(length))
      val piece = PlanExamples.piece("map", PieceLabel("MAP", listOf(1)), "hard-maple", size)
      val plan = planLumber(needs, listOf(piece), profile)
      val planned = plan.pieces.single()
      assertEquals(sections, planned.sections.size, what)
      return cuttingDiagram(planned, plan.strips, Woods(emptyList()), profile, Examples.fmt)
    }
  }

  @Test
  fun aNarrowStripsNumberIsInsideIt() {
    val half = Length.inches(0, 1, 2)
    val measure = StageDiagramSvgBuilder.labelMeasure(SCREEN_PIXELS_PER_INCH)
    for ((narrow, sections) in
      listOf(
        Narrow(half, strips = 6, each = 23, length = 50) to 2,
        Narrow(half, strips = 9, each = 23, length = 73) to 3,
        Narrow(half, strips = 6, each = 4, length = 40) to 2,
        // Barely tall enough for a number, with the next strip's close under it.
        Narrow(Length.inches(1), strips = 6, each = 23, length = 50) to 2,
      )) {
      val placed = place(narrow.diagram(sections), measure)
      assertEquals(emptyList(), placed.labels.filter { it.leader != null }, narrow.what)
      // Not the piece's name, which is on the end left over.
      val numbers = placed.labels.filter { it.fill != null && " " !in it.text }
      assertEquals(narrow.strips, numbers.size, narrow.what)
      for (number in numbers) {
        val (x, y, w, h) = extent(placed.shapes[number.owner!!])
        val inside =
          number.x > x &&
            number.y > y &&
            number.x + number.width < x + w &&
            number.y + number.height < y + h
        assertTrue(inside, "${narrow.what}: $number")
      }
    }
  }

  /**
   * Strips too thin for their numbers even when stretched, with leaders from the margins. The 80"
   * piece has a long end left over, which puts its left-hand section in the middle of the drawing.
   */
  @Test
  fun aThinStripsLeaderCrossesNoOtherStrip() {
    val measure = StageDiagramSvgBuilder.labelMeasure(SCREEN_PIXELS_PER_INCH)
    for ((length, sections) in listOf(23 to 1, 50 to 1, 50 to 2, 80 to 2)) {
      val thin = Narrow(Length.inches(0, 1, 8), strips = 3 * sections, each = 23, length)
      val what = thin.what
      val placed = place(thin.diagram(sections), measure)
      val strips =
        placed.shapes.withIndex().filter { (_, e) ->
          e is DiagramElement.Polygon && !e.hatched
        }
      val leaders =
        placed.labels.filter { l -> l.leader != null && strips.any { it.index == l.owner } }
      // The middle and last strip of each section have no room beside them, and the first has none
      // under the piece's name.
      assertTrue(leaders.size >= 2 * sections, "$what: $leaders")
      for (a in leaders) {
        // A break splits each strip in two: the letter is the first part's, and its leader may come
        // to the other.
        val own = a.owner!!..a.owner + 1
        val (endX, endY) = a.leader!!.last()
        val reached = strips.filter { (_, strip) ->
          val (x, y, w, h) = extent(strip)
          endX in x..x + w && endY in y..y + h
        }
        assertTrue(reached.single().index in own, "$what: '${a.text}' leads to $reached")
        for ((i, strip) in strips) {
          val box = extent(strip)
          if (i in own) continue
          val crossed = a.leader.zipWithNext().any { (p, q) -> crosses(p, q, box) }
          assertFalse(crossed, "$what: the leader of '${a.text}' crosses $strip")
        }
      }
      val runs = leaders.map { it.leader!!.takeLast(2) }
      for ((i, a) in runs.withIndex()) {
        for (b in runs.drop(i + 1)) assertFalse(overlap(a, b), "$what: $a is over $b")
      }
    }
  }

  /** Whether two level runs lie on one line and share some of it. */
  private fun overlap(a: List<Pair<Double, Double>>, b: List<Pair<Double, Double>>): Boolean {
    val (ax1, ax2) = a.map { it.first }.sorted()
    val (bx1, bx2) = b.map { it.first }.sorted()
    return abs(a.first().second - b.first().second) < TOLERANCE && ax1 < bx2 && bx1 < ax2
  }

  /** A gap from the left end, or less in a shape with no room for that. */
  @Test
  fun aLabelAtLeftIsInsideItsShapeHoweverShortThatIs() {
    fun box(y: Double, width: Double) =
      DiagramElement.Box(0.0, y, width, 1.0, walnut, "$y", atLeft = LabelAtLeft(0.0 to y))
    val diagram = Diagram(4.0, 4.0, listOf(box(0.0, 4.0), box(1.5, 1.1), box(3.0, 1.0)))
    val labels = place(diagram, fixed(1.0, 0.5)).labels
    for ((x, label) in listOf(0.2, 0.05, 0.0).zip(labels)) {
      assertEquals(x, label.x, TOLERANCE, "$label")
      assertEquals(walnut, label.fill)
      assertEquals(LabelAlign.START, label.align)
    }
  }

  @Test
  fun crowdedDimensionsMoveLeftThenToATier() {
    // Two measurements 0.2" apart near the left edge, with a filled board just past them: the
    // first label fits only past the line's near end, left of the drawing; the second fits nowhere
    // and goes on a tier under the board, which is below the middle of the drawing.
    val diagram =
      Diagram(
        width = 5.0,
        height = 3.0,
        elements =
          listOf(
            DiagramElement.Dimension(0.0, 1.1, 0.2, 1.1, "first"),
            DiagramElement.Dimension(0.2, 1.1, 0.4, 1.1, "second"),
            DiagramElement.Box(0.5, 0.0, 4.0, 2.0, walnut, null),
          ),
      )
    val placed = place(diagram, fixed(1.0, 0.2))
    val (first, second) = placed.labels
    // The drawing grew left by the first label and a gap, and everything moved right to match.
    val dx = 1.0 + 0.08 + 0.08
    assertEquals(0.08, first.x, TOLERANCE)
    assertEquals(LabelAlign.END, first.align)
    assertEquals(dx - 0.08, first.x + first.width, TOLERANCE)
    assertEquals(DiagramElement.Box(0.5 + dx, 0.0, 4.0, 2.0, walnut, null), placed.shapes[2])
    assertEquals(5.0 + dx, placed.width, TOLERANCE)
    assertEquals(2.08, second.y, TOLERANCE)
    val leader = assertNotNull(second.leader)
    // A straight leader from the label's top edge up to the middle of its measurement.
    assertEquals(listOf(0.3 + dx to 2.08, 0.3 + dx to 1.1), leader)
    assertNull(second.fill)
    assertEquals(1, second.owner)
  }

  @Test
  fun aTierForTheTopHalfGoesAboveWithItsLeaderOffTheWood() {
    // A measurement across the top of a board, boxed in by a second board above it: its label
    // fits nowhere beside it, so it goes on a tier above everything, not through the board below.
    val diagram =
      Diagram(
        width = 6.0,
        height = 4.0,
        elements =
          listOf(
            DiagramElement.Box(0.0, 1.5, 6.0, 2.5, walnut, null),
            DiagramElement.Box(0.0, 0.5, 2.0, 0.9, walnut, null),
            DiagramElement.Box(2.6, 0.5, 3.4, 0.9, walnut, null),
            DiagramElement.Dimension(2.1, 1.45, 2.5, 1.45, "gap"),
          ),
      )
    val placed = place(diagram, fixed(1.0, 0.2))
    val label = placed.labels.single()
    assertTrue(
      label.y + label.height <= placed.shapes[1].let { (it as DiagramElement.Box).y },
      "$label",
    )
    val leader = assertNotNull(label.leader)
    // Through the slot between the upper boards: up from the measurement's middle.
    val board = placed.shapes[0] as DiagramElement.Box
    assertTrue(leader.all { (_, y) -> y <= board.y + TOLERANCE }, "$leader")
  }

  /**
   * A measurement in a pocket in the lower half: wood above it, at both ends and in a [block] under
   * its middle, so its label fits nowhere beside it and goes on the tier under everything.
   */
  private fun pocket(block: DiagramElement.Box) =
    Diagram(
      width = 6.0,
      height = 4.0,
      elements =
        listOf(
          DiagramElement.Box(0.0, 0.0, 6.0, 2.3, walnut, null),
          DiagramElement.Box(0.0, 2.3, 1.7, 0.5, walnut, null),
          DiagramElement.Box(4.3, 2.3, 1.7, 0.5, walnut, null),
          block,
          DiagramElement.Dimension(2.0, 2.5, 4.0, 2.5, "pocket"),
        ),
    )

  private fun assertLeaderOffTheWood(placed: PlacedDiagram) {
    val leader = assertNotNull(placed.labels.single().leader)
    for ((p, q) in leader.zipWithNext()) {
      for (b in placed.shapes.filterIsInstance<DiagramElement.Box>()) {
        assertFalse(crosses(p, q, listOf(b.x, b.y, b.w, b.h)), "$p-$q crosses $b")
      }
    }
  }

  @Test
  fun aLeaderThatWouldCrossWoodSlidesAlongItsTier() {
    // A thin block under the middle: a straight leader down would split it, so the label slides
    // to the drawing's left edge and its leader runs at a slant past the block.
    val placed =
      place(pocket(DiagramElement.Box(2.95, 2.6, 0.1, 1.4, walnut, null)), fixed(0.5, 0.2))
    val label = placed.labels.single()
    assertEquals(0.0, label.x, TOLERANCE)
    assertEquals(4.08, label.y, TOLERANCE)
    assertEquals(2, assertNotNull(label.leader).size)
    assertLeaderOffTheWood(placed)
  }

  @Test
  fun aLeaderWithNoStraightWayOutGoesRoundTheMargin() {
    // A wide block: no straight leader from the tier misses it, so the leader goes out to the left
    // margin, down it, and in to the label.
    val placed =
      place(pocket(DiagramElement.Box(2.5, 2.6, 1.0, 1.4, walnut, null)), fixed(0.5, 0.2))
    val label = placed.labels.single()
    val leader = assertNotNull(label.leader)
    assertEquals(3, leader.size, "$leader")
    // The margin is a gap left of the drawing, which moved right by two gaps to hold it.
    assertEquals(0.08, leader[0].first, TOLERANCE)
    assertEquals(leader[0].first, leader[1].first, TOLERANCE)
    assertEquals(label.x, leader[0].first, TOLERANCE)
    assertEquals(3.0 + 0.16, leader[2].first, TOLERANCE)
  }

  @Test
  fun aLabelKeepsClearOfAnotherMeasurementAndItsTicks() {
    // Above the lower line are the upper line and its ticks: the lower label goes under its own.
    val diagram =
      Diagram(
        4.0,
        4.0,
        listOf(
          DiagramElement.Dimension(1.0, 1.85, 3.0, 1.85, "upper"),
          DiagramElement.Dimension(1.0, 2.0, 3.0, 2.0, "lower"),
        ),
      )
    val labels = place(diagram, fixed(0.5, 0.1)).labels
    val lower = labels.single { it.text == "lower" }
    assertTrue(lower.y > 2.0, "$lower")
  }

  @Test
  fun aCaptionOnATierHasNoLeaderButANoteBesideAPieceDoes() {
    // Just under a board, three captions at one spot: the third, with its spot, the line above (the
    // board) and the line below taken, goes to a tier alone. A note written on the board goes to a
    // tier with a leader to its spot.
    val diagram =
      Diagram(
        4.0,
        3.0,
        listOf(
          DiagramElement.Box(0.0, 0.0, 4.0, 2.0, walnut, null),
          DiagramElement.Text(0.0, 2.3, "first"),
          DiagramElement.Text(0.0, 2.3, "second"),
          DiagramElement.Text(0.0, 2.3, "caption"),
          DiagramElement.Text(1.0, 1.0, "note"),
        ),
      )
    val labels = place(diagram, fixed(1.0, 0.2)).labels.associateBy { it.text }
    val caption = labels.getValue("caption")
    assertTrue(caption.y > labels.getValue("second").y, "$caption")
    assertNull(caption.leader)
    assertNotNull(labels.getValue("note").leader)
  }

  @Test
  fun aLaterLabelKeepsOffAnEarlierLeader() {
    // The pocket's leader runs down the left margin at x = -0.08 from y = 2.5; a note written on
    // that margin afterwards moves off it.
    val pocket = pocket(DiagramElement.Box(2.5, 2.6, 1.0, 1.4, walnut, null))
    val withNote = pocket.copy(elements = pocket.elements + DiagramElement.Text(-0.3, 3.3, "d"))
    val placed = place(withNote, fixed(0.5, 0.2))
    val (measure, note) = placed.labels
    val leader = assertNotNull(measure.leader)
    for ((p, q) in leader.zipWithNext()) {
      assertFalse(
        crosses(p, q, listOf(note.x, note.y, note.width, note.height)),
        "$note on $leader",
      )
    }
  }

  @Test
  fun aLimitKeepsALabelWithinTheRoom() {
    // An upright measurement near the right edge: its label goes right of it, past the 4" room,
    // unless the limit sends it to the left of the line.
    val diagram = Diagram(4.0, 4.0, listOf(DiagramElement.Dimension(3.9, 1.0, 3.9, 3.0, "2\"")))
    assertEquals(LabelAlign.START, place(diagram, fixed(0.5, 0.2)).labels.single().align)
    val label = place(diagram, fixed(0.5, 0.2), limit = 4.0).labels.single()
    assertEquals(LabelAlign.END, label.align)
    assertEquals(3.82, label.x + label.width, TOLERANCE)
  }

  @Test
  fun labelsOnOneRowKeepHalfAGapApart() {
    val diagram =
      Diagram(
        6.0,
        3.0,
        listOf(DiagramElement.Text(1.0, 2.0, "first"), DiagramElement.Text(2.02, 2.0, "second")),
      )
    val (first, second) = place(diagram, fixed(1.0, 0.25)).labels
    // Flush beside the first would leave 0.02 between them, less than half of the 0.1 gap.
    assertEquals(first.y, 1.8, TOLERANCE)
    assertTrue(second.y != first.y, "$second")
  }

  @Test
  fun labelThatFitsStaysPut() {
    val diagram = Diagram(4.0, 1.0, listOf(DiagramElement.Box(0.0, 0.0, 4.0, 1.0, walnut, "1A")))
    val label = place(diagram, fixed(0.3, 0.2)).labels.single()
    assertEquals(1.85, label.x, TOLERANCE)
    assertEquals(0.4, label.y, TOLERANCE)
    assertNull(label.leader)
    assertEquals(walnut, label.fill)
  }

  @Test
  fun labelTooBigForItsShapeGoesAboveOnThePage() {
    val diagram =
      Diagram(4.0, 3.0, listOf(DiagramElement.Box(1.0, 1.0, 1.0, 1.0, walnut, "long name")))
    val label = place(diagram, fixed(1.5, 0.2)).labels.single()
    assertEquals(0.75, label.x, TOLERANCE)
    assertTrue(label.y + label.height <= 1.0 + TOLERANCE && label.y > 0.5, "$label")
    assertNull(label.fill)
    assertNull(label.leader)
  }

  @Test
  fun textMovesAboveWhenItsAnchorIsTaken() {
    val diagram =
      Diagram(
        6.0,
        3.0,
        listOf(
          DiagramElement.Text(1.0, 2.0, "first"),
          DiagramElement.Text(1.5, 2.0, "second"),
        ),
      )
    val (first, second) = place(diagram, fixed(1.0, 0.25)).labels
    // The top is the baseline less four fifths of the height.
    assertEquals(1.8, first.y, TOLERANCE)
    assertEquals(1.5, second.x, TOLERANCE)
    // A line above, and half a gap more so the two keep apart.
    assertEquals(1.5, second.y, TOLERANCE)
  }

  @Test
  fun aLabelAtTheTopGrowsTheDrawingUpward() {
    val diagram =
      Diagram(
        6.0,
        3.0,
        listOf(DiagramElement.Text(1.0, 0.2, "first"), DiagramElement.Text(1.5, 0.2, "second")),
      )
    val placed = place(diagram, fixed(1.0, 0.25))
    val (first, second) = placed.labels
    // The second goes a line and half a gap above the first, 0.3 past the top; the drawing grows
    // by that and a gap, and everything moves down to match.
    assertEquals(0.1, second.y, TOLERANCE)
    assertEquals(0.4, first.y, TOLERANCE)
    assertEquals(3.4, placed.height, TOLERANCE)
    assertEquals(6.0, placed.width, TOLERANCE)
  }

  @Test
  fun boundsGrow() {
    val diagram =
      Diagram(
        width = 1.0,
        height = 1.0,
        elements =
          listOf(
            DiagramElement.Box(0.0, 0.0, 1.0, 1.0, walnut, "a"),
            DiagramElement.Box(0.0, 0.0, 1.0, 1.0, walnut, "b"),
          ),
      )
    val placed = place(diagram, fixed(2.0, 0.4))
    // "a" goes above the boxes and "b" below them, both wider than the drawing.
    assertTrue(placed.height > diagram.height + 2 * 0.4, "height ${placed.height}")
    assertTrue(placed.width >= 2.0, "width ${placed.width}")
  }

  @Test
  fun shapesKeepEverythingButTheirLabels() {
    val diagram =
      Diagram(
        4.0,
        2.0,
        listOf(
          DiagramElement.Box(0.0, 0.0, 4.0, 1.0, walnut, "1A", hatched = true),
          DiagramElement.Text(0.0, 1.5, "note"),
          DiagramElement.Line(0.0, 1.0, 4.0, 1.0),
          DiagramElement.Dimension(0.0, 1.5, 4.0, 1.5, "4\""),
        ),
      )
    val shapes = place(diagram, fixed(0.3, 0.2)).shapes
    assertEquals(
      listOf(
        DiagramElement.Box(0.0, 0.0, 4.0, 1.0, walnut, null, hatched = true),
        DiagramElement.Line(0.0, 1.0, 4.0, 1.0),
        DiagramElement.Dimension(0.0, 1.5, 4.0, 1.5, ""),
      ),
      shapes,
    )
  }

  @Test
  fun verticalDimensionLabelSitsBesideIt() {
    val diagram = Diagram(4.0, 4.0, listOf(DiagramElement.Dimension(1.0, 1.0, 1.0, 3.0, "2\"")))
    val label = place(diagram, fixed(0.5, 0.2)).labels.single()
    assertEquals(1.08, label.x, TOLERANCE)
    assertEquals(LabelAlign.START, label.align)
    assertEquals(1.9, label.y, TOLERANCE)
  }

  @Test
  fun exampleDBevelRipLabelsAreAllPresentAndApart() {
    val stage = stages(Examples.d).single { it.kind == StageKind.RIP_BEVELS }
    val diagram = assertNotNull(stage.diagram)
    val placed = place(diagram, svgMeasure)
    val texts = placed.labels.map { it.text }
    for (name in listOf("Black Walnut blank", "Fence", "Hard Maple blank")) {
      assertTrue(name in texts, "'$name' missing from $texts")
    }
    val dimensions = diagram.elements.filterIsInstance<DiagramElement.Dimension>()
    assertTrue(dimensions.size >= 4, "$dimensions")
    for (d in dimensions) assertTrue(d.label in texts, "'${d.label}' missing from $texts")
    assertApart(diagram, placed, "example D bevel rip", svgMeasure)
    // The labels are not stacked in one place: no two share a top-left corner.
    val corners = placed.labels.map { it.x to it.y }
    assertEquals(corners.size, corners.distinctBy { (x, y) -> round(x) to round(y) }.size)
  }

  @Test
  fun exampleDFenceAdvanceSitsAboveItsLine() {
    val stage = stages(Examples.d).single { it.kind == StageKind.RIP_BEVELS }
    val diagram = assertNotNull(stage.diagram)
    // The fence advance is the measurement drawn above the blank, between the first two cuts.
    // Shapes are the elements less the notes, so the measurement is found among those.
    val shapes = diagram.elements.filter { it !is DiagramElement.Text }
    val index = shapes.indexOf(shapes.filterIsInstance<DiagramElement.Dimension>().minBy { it.y1 })
    val placed = place(diagram, svgMeasure)
    val advance = placed.shapes[index] as DiagramElement.Dimension
    val label = placed.labels.single { it.owner == index }
    // "Cut 1" is written under the table, so the advance has the spot right above its line.
    assertNull(label.leader)
    assertEquals(LabelAlign.CENTRE, label.align)
    assertEquals(advance.y1 - svgMeasure.gap(), label.y + label.height, TOLERANCE)
  }

  @Test
  fun labelsBesideALineAreDrawnFromTheEdgeNearestIt() {
    val diagram =
      Diagram(
        8.0,
        3.0,
        listOf(
          DiagramElement.Box(2.0, 0.0, 2.0, 0.9, walnut, null),
          DiagramElement.Box(2.0, 1.1, 2.0, 1.0, walnut, null),
          DiagramElement.Dimension(2.5, 1.0, 3.5, 1.0, "right"),
          DiagramElement.Box(4.1, 0.9, 3.0, 0.2, walnut, null),
          DiagramElement.Dimension(2.5, 1.0, 3.5, 1.0, "left"),
          DiagramElement.Text(0.0, 2.8, "note"),
          DiagramElement.Box(5.0, 2.0, 2.0, 0.8, walnut, "1A"),
        ),
      )
    val labels = place(diagram, fixed(0.5, 0.2)).labels.associateBy { it.text }
    val right = labels.getValue("right")
    assertEquals(LabelAlign.START, right.align)
    assertEquals(3.58, right.x, TOLERANCE)
    val left = labels.getValue("left")
    assertEquals(LabelAlign.END, left.align)
    assertEquals(2.42, left.x + left.width, TOLERANCE)
    assertEquals(LabelAlign.START, labels.getValue("note").align)
    assertEquals(LabelAlign.CENTRE, labels.getValue("1A").align)
  }

  @Test
  fun theMeasureSetsTheRoomBesideLabels() {
    val diagram = Diagram(4.0, 4.0, listOf(DiagramElement.Dimension(1.0, 2.0, 3.0, 2.0, "2\"")))
    val wide =
      object : LabelMeasure {
        override fun size(text: String) = 0.5 to 0.2

        override fun gap() = 0.3
      }
    assertEquals(1.5, place(diagram, wide).labels.single().y, TOLERANCE)
    // By default the room is two fifths of a line.
    assertEquals(1.72, place(diagram, fixed(0.5, 0.2)).labels.single().y, TOLERANCE)
    assertEquals(0.08, fixed(0.5, 0.2).gap(), TOLERANCE)
  }

  private fun round(v: Double) = (v * 1000).toLong()

  private companion object {
    const val TOLERANCE = 1e-9

    /** The smallest scale the app draws a diagram at. */
    const val SCREEN_PIXELS_PER_INCH = 15.0
  }
}
