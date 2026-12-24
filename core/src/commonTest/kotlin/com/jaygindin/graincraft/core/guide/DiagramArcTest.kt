package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.wood.Rgb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The ring arc as a diagram element: its curve, and how it is placed and drawn. */
class DiagramArcTest {
  @Test
  fun arcCurveStaysInsideTheBoardEnd() {
    val down = DiagramElement.Arc(1.0, 2.0, 10.0, 4.0, heartUp = false, fill = null).curve()
    assertEquals(2.0 to 5.0, down.start)
    assertEquals(10.0 to 5.0, down.end)
    // A quadratic curve's middle lies halfway to its control point.
    assertEquals(3.0, (down.start.second + down.control.second) / 2)
    assertEquals(6.0, down.control.first)
    val up = DiagramElement.Arc(1.0, 2.0, 10.0, 4.0, heartUp = true, fill = null).curve()
    assertEquals(2.0 to 3.0, up.start)
    assertEquals(5.0, (up.start.second + up.control.second) / 2)
  }

  @Test
  fun arcsMoveWithTheDrawingWhenLabelsGrowIt() {
    val wood = Rgb.hex("#5C4033")
    val diagram =
      Diagram(
        1.0,
        1.0,
        listOf(
          DiagramElement.Box(0.0, 0.0, 1.0, 1.0, wood, "a label far wider than its box"),
          DiagramElement.Arc(0.0, 0.0, 1.0, 1.0, heartUp = false, fill = wood),
        ),
      )
    val placed = place(diagram, StageDiagramSvgBuilder.labelMeasure(24.0))
    val (box, arc) = placed.shapes
    box as DiagramElement.Box
    arc as DiagramElement.Arc
    assertTrue(box.x > 0, "the label grows the drawing to the left")
    assertEquals(box.x to box.y, arc.x to arc.y)
  }

  @Test
  fun svgDrawsEachArcAsACurveInInkThatShowsOnItsWood() {
    fun arc(x: Double, fill: String) =
      DiagramElement.Arc(x, 0.0, 2.0, 1.0, heartUp = false, fill = Rgb.hex(fill))
    val svg =
      StageDiagramSvgBuilder.svg(
        Diagram(4.0, 1.0, listOf(arc(0.0, "#3B2A20"), arc(2.0, "#F2E3C6"))),
        pixelsPerInch = 10.0,
      )
    assertTrue(
      """<path d="M2 7.5Q10 -2.5 18 7.5" fill="none" stroke="#F7F1E8" stroke-width="1"/>""" in svg,
      svg,
    )
    assertTrue(
      """<path d="M22 7.5Q30 -2.5 38 7.5" fill="none" stroke="#2A211A" stroke-width="1"/>""" in svg,
      svg,
    )
  }
}
