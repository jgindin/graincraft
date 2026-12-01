package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.packet.STAGE_PIXELS_PER_INCH
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.Rgb
import com.jaygindin.graincraft.core.wood.Woods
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
      is DiagramElement.Line -> null
    }

  /** An element's extent as x, y, w, h: a text's is its anchor point. */
  private fun extent(e: DiagramElement): List<Double> {
    val points =
      when (e) {
        is DiagramElement.Box -> listOf(e.x to e.y, e.x + e.w to e.y + e.h)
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

  /**
   * Labels are placed in element order, one per labelled element, so each is matched to its own
   * element by position, not by text, which several shapes may share.
   */
  private fun assertApart(diagram: Diagram, placed: PlacedDiagram, what: String, gap: Double) {
    val owners = diagram.elements.indices.filter { labelOf(diagram.elements[it]) != null }
    assertEquals(owners.map { labelOf(diagram.elements[it]) }, placed.labels.map { it.text }, what)
    for ((i, a) in placed.labels.withIndex()) {
      for (b in placed.labels.drop(i + 1)) {
        assertFalse(a.overlaps(b), "$what: '${a.text}' overlaps '${b.text}'")
      }
      for ((j, e) in diagram.elements.withIndex()) {
        if (j == owners[i] || !isFilled(e)) continue
        val box = extent(e)
        assertFalse(
          a.overlaps(box[0], box[1], box[2], box[3]),
          "$what: '${a.text}' overlaps a filled shape at $box",
        )
      }
      val far = a.distanceTo(extent(diagram.elements[owners[i]])) > a.height + gap + TOLERANCE
      assertTrue(!far || a.leader != null, "$what: '${a.text}' is far from its element unled")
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
        assertApart(diagram, placed, what, svgMeasure.gap())
      }
    }
    assertTrue(diagrams > examples.size, "only $diagrams diagrams")
  }

  @Test
  fun crowdedDimensionsMoveToTiers() {
    // Two measurements 0.2" apart near the left edge, with a filled board just past them: neither
    // label fits above, below or beside its line.
    val diagram =
      Diagram(
        width = 5.0,
        height = 3.0,
        elements =
          listOf(
            DiagramElement.Dimension(0.0, 1.0, 0.2, 1.0, "first"),
            DiagramElement.Dimension(0.2, 1.0, 0.4, 1.0, "second"),
            DiagramElement.Box(0.5, 0.0, 4.0, 2.0, walnut, null),
          ),
      )
    val placed = place(diagram, fixed(1.0, 0.2))
    val (first, second) = placed.labels
    assertTrue(first.y >= 2.0, "the first label sits under the board: $first")
    assertTrue(second.y >= first.y + first.height, "the second is a tier lower: $second")
    assertEquals(0.0, second.x, TOLERANCE)
    val leader = assertNotNull(second.leader)
    // The leader runs from the label's top edge to the middle of its measurement.
    assertEquals(0.3, leader.x2, TOLERANCE)
    assertEquals(1.0, leader.y2, TOLERANCE)
    assertEquals(second.y, leader.y1, TOLERANCE)
    assertNull(second.fill)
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
    assertEquals(1.55, second.y, TOLERANCE)
  }

  @Test
  fun aLabelAtTheTopMovesBelowRatherThanOffThePage() {
    val diagram =
      Diagram(
        6.0,
        3.0,
        listOf(DiagramElement.Text(1.0, 0.2, "first"), DiagramElement.Text(1.5, 0.2, "second")),
      )
    val (first, second) = place(diagram, fixed(1.0, 0.25)).labels
    assertEquals(0.0, first.y, TOLERANCE)
    assertEquals(0.25, second.y, TOLERANCE)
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
    assertTrue(placed.labels.any { it.leader != null }, "${placed.labels}")
    assertTrue(placed.height > diagram.height, "height ${placed.height}")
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
    assertApart(diagram, placed, "example D bevel rip", svgMeasure.gap())
    // The labels are not stacked in one place: no two share a top-left corner.
    val corners = placed.labels.map { it.x to it.y }
    assertEquals(corners.size, corners.distinctBy { (x, y) -> round(x) to round(y) }.size)
  }

  @Test
  fun exampleDFenceAdvanceHugsTheEndOfItsLine() {
    val stage = stages(Examples.d).single { it.kind == StageKind.RIP_BEVELS }
    val diagram = assertNotNull(stage.diagram)
    // The fence advance is the measurement drawn above the blank, between the first two cuts.
    val advance = diagram.elements.filterIsInstance<DiagramElement.Dimension>().minBy { it.y1 }
    val label = place(diagram, svgMeasure).labels.single { it.text == advance.label }
    // "Cut 1" takes the spot above it, so it sits past the line's near end, drawn from its right
    // edge, which is one gap from the end tick.
    assertEquals(LabelAlign.END, label.align)
    val end = minOf(advance.x1, advance.x2)
    assertEquals(end - svgMeasure.gap(), label.x + label.width, TOLERANCE)
    assertTrue(label.y < advance.y1 && advance.y1 < label.y + label.height, "$label")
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
  }
}
