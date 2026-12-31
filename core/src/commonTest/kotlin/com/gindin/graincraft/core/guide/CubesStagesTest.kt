package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.Examples.inch
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.fabrication.cutListOf
import com.gindin.graincraft.core.patterns.build
import com.gindin.graincraft.core.patterns.run
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.wood.Woods
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Worked example D's build guide: the bevel rips, the band glue-up and the shifted rows. */
class CubesStagesTest {
  private val cubes by lazy { stagesOf(Examples.d) }

  private fun stagesOf(d: BoardDesign): List<Stage> {
    val profile = ShopProfile()
    val result = build(d.grainMode, d.finished, d.pattern, profile)
    val parts = cutListOf(result.recipe, profile)
    return planStages(
      d,
      run(result),
      parts,
      Woods(emptyList()),
      profile,
      Examples.fmt,
    )
  }

  private fun List<Stage>.of(kind: StageKind): Stage = single { it.kind == kind }

  private fun Stage.text(): String = (stepTexts + callouts.map { it.text }).joinToString("\n")

  @Test
  fun bevelRipStacksTheTriangleBlankUnderTheLongOne() {
    val diagram = assertNotNull(cubes.of(StageKind.RIP_BEVELS).diagram)
    val filled =
      diagram.elements.filterIsInstance<DiagramElement.Polygon>().filter { it.fill != null }
    val triangle = filled.single { it.points.size == 5 }
    // Under the walnut blank and its measurements, at the same left edge, so the drawing is only
    // as wide as the walnut blank, its fence and the margins: 0.5 + 10.799 + 0.25 + 0.5.
    // The walnut blank's lowest measurement is its full width, longer than the triangle blank.
    val walnutFoot =
      diagram.elements
        .filterIsInstance<DiagramElement.Dimension>()
        .filter { d -> maxOf(d.x1, d.x2) > triangle.points.maxOf { it.first } }
        .maxOf { it.y1 }
    assertTrue(triangle.points.minOf { it.second } > walnutFoot, "${triangle.points}")
    assertEquals(0.5, triangle.points.minOf { it.first }, 1e-6)
    assertEquals(0.5 + 10.799 + 0.25 + 0.5, diagram.width, 1e-3)
  }

  @Test
  fun cubesStagesBevelRipThenGlueOneBand() {
    assertEquals(
      listOf(
        StageKind.MILL,
        StageKind.PREPARE,
        StageKind.RIP_BEVELS,
        StageKind.GLUE_PANELS,
        StageKind.FLATTEN_PANELS,
        StageKind.CROSSCUT,
        StageKind.ARRANGE_AND_GLUE,
        StageKind.FLATTEN_BOARD,
        StageKind.TRIM,
        StageKind.FINISH,
      ),
      cubes.map { it.kind },
    )
    assertEquals((1..10).toList(), cubes.map { it.number })
  }

  @Test
  fun cubesMillTheBlanksToTheSixtyFourth() {
    val mill = cubes.of(StageKind.MILL)
    val rows = mill.steps.filterIsInstance<StageStep.Table>().single().rows
    assertEquals(
      listOf(
        "1",
        "Black Walnut",
        """10-51/64" (10.799") × 55/64" (0.866") × 19-1/2"""",
        "panels 1A, 1B",
        """Plane 5/4 stock to 55/64" (0.866"), then rip to 10-51/64" (10.799").""",
      ),
      rows.first(),
    )
    val maple = rows.single { it[1] == "Hard Maple" }
    assertEquals("17", maple[0])
    assertEquals("""1-47/64" (1.732") × 17/32" (0.531") × 19-1/2"""", maple[2])
  }

  @Test
  fun cubesBevelRipStageSetsTheTiltFenceAndClosingCheck() {
    val rip = cubes.of(StageKind.RIP_BEVELS)
    assertEquals("Bevel-rip the strips", rip.title)
    val text = rip.text()
    assertTrue("Tilt the blade 30° from square" in text, text)
    assertTrue(
      "Rip the Black Walnut blank into 8 strips, with the blade tilted away from the fence so " +
        "each strip comes off the far side of the blade: set the fence so the first cut takes an " +
        """offcut 1/2" (0.500") wide off the far end of the face on the table, then move the """ +
        """fence 1-9/64" (1.144") closer to the blade for each strip. The last cut leaves 1" """ +
        """(1.000") against the fence on the table face. Each strip is a rhombus 1" (1.000") on """ +
        "a side." in rip.stepTexts,
      text,
    )
    assertTrue("Rip the Black Cherry blank into 8 strips" in text, text)
    assertTrue(
      "After 8 strips, the band should measure 13-55/64\" (13.856\"); set the fence from a test " +
        "strip." in rip.stepTexts,
      text,
    )
    assertTrue("each of the 17 Hard Maple blanks" in text, text)
    assertTrue("1/32\" (0.031\")" in text, text)
    assertTrue(rip.callouts.any { it.kind == CalloutKind.WARNING && "riving knife" in it.text })
    val diagram = assertNotNull(rip.diagram)
    // The 8 rhombi of a blank and one triangle, with the cuts dashed: 9 in the blank and 2 bevels.
    assertEquals(9, diagram.elements.count { it is DiagramElement.Polygon && it.fill != null })
    assertEquals(11, diagram.elements.count { it is DiagramElement.Line && it.dashed })
    assertTrue(diagram.elements.any { it is DiagramElement.Text && it.text == "Fence" })
    // The outlined waste, by its widths on the table face (the drawing's lowest y) and the top
    // face: the remnant at the fence end, 1" on the table, and the first cut's offcut at the far
    // end, 1/2" on the table and nothing on top.
    val waste =
      diagram.elements
        .filterIsInstance<DiagramElement.Polygon>()
        .filter { it.fill == null }
        .sortedBy { p -> p.points.minOf { it.first } }
        .map { p ->
          val table = p.points.maxOf { it.second }
          val top = p.points.minOf { it.second }
          fun across(y: Double) =
            p.points
              .filter { abs(it.second - y) < 1e-9 }
              .let { e -> e.maxOf { it.first } - e.minOf { it.first } }
          across(table) to across(top)
        }
    assertEquals(2, waste.size)
    assertEquals(1.0, waste[0].first, 1e-6)
    assertEquals(0.5, waste[1].first, 1e-6)
    assertEquals(0.0, waste[1].second, 1e-6)
  }

  @Test
  fun cubesBandIsGluedAsTwoSubPanelsAlongAZigzag() {
    val glue = cubes.of(StageKind.GLUE_PANELS)
    assertEquals("Glue up the band", glue.title)
    val text = glue.text()
    assertTrue(
      "The band, panel 1, is made as 2 sub-panels (1A and 1B), each narrow enough for the " +
        "thickness planer and the crosscut. They meet along a zigzag of piece edges: up the side " +
        "of an up triangle, then between a right and a left parallelogram." in glue.stepTexts,
      text,
    )
    assertTrue(
      "Glue up sub-panel 1A from periods 1 to 4, with the extra up triangle at its start: 17 " +
        "pieces, 8-21/32\" (8.660\") across at its widest." in glue.stepTexts,
      text,
    )
    assertTrue(
      "Glue up sub-panel 1B from periods 5 to 8: 16 pieces, 7-51/64\" (7.794\") across at its " +
        "widest." in glue.stepTexts,
      text,
    )
    assertTrue(
      "Dry-fit each sub-panel's pieces, period by period, with the clamps set, before you " +
        "spread any glue." in glue.stepTexts,
      text,
    )
    assertTrue("a Black Walnut left parallelogram and a Black Cherry right" in text, text)
    assertTrue("The band stands 1-9/16\" tall, and every piece is 19-1/2\" long." in text, text)
    val diagram = assertNotNull(glue.diagram)
    assertEquals(33, diagram.elements.count { it is DiagramElement.Polygon })
  }

  @Test
  fun aWoodsNameTakesTheArticleItsFirstLetterNeeds() {
    val pattern = Examples.d.pattern as PatternSpec.TumblingCubes
    val glue = stagesOf(Examples.d.copy(pattern = pattern.copy(right = "osage-orange")))
    val text = glue.of(StageKind.GLUE_PANELS).text()
    assertTrue("a Black Walnut left parallelogram and an Osage Orange right" in text, text)
  }

  @Test
  fun cubesFlattenCrosscutAndShiftEveryOtherRowHalfAPeriod() {
    val flatten = cubes.of(StageKind.FLATTEN_PANELS)
    assertTrue(
      "Flatten 1A and 1B with the thickness planer, from 1-9/16\" to 1-1/2\", the row height." in
        flatten.stepTexts,
      flatten.text(),
    )
    val cut = cubes.of(StageKind.CROSSCUT)
    assertTrue("Cut 10 slices 1-5/8\" thick from sub-panel 1A." in cut.stepTexts, cut.text())
    val arrange = cubes.of(StageKind.ARRANGE_AND_GLUE)
    assertTrue(
      "Shift every other row (rows 2, 4, 6, …) 55/64\" (0.866\") across the width, half a " +
        "period, so each row's down triangles meet the next row's up triangles in the cubes' top " +
        "faces." in arrange.stepTexts,
      arrange.text(),
    )
    assertTrue(
      """Glue the rows into a block 15" long and 16-29/64" (16.454") wide; the sides are """ +
        "trimmed later." in arrange.stepTexts,
      arrange.text(),
    )
    val trim = cubes.of(StageKind.TRIM)
    assertTrue(
      """Trim both sides to make the board 12" wide, taking 2-15/64" (2.227") from each side, """ +
        "measured from the outermost tips." in trim.stepTexts,
      trim.text(),
    )
  }

  @Test
  fun anUnsplitBandDryFitsTheBandsPieces() {
    val small = Examples.d.copy(finished = Dimensions(inch(10), inch(6), inch(1, 1, 2)))
    val glue = stagesOf(small).of(StageKind.GLUE_PANELS)
    assertTrue(
      "Dry-fit the band's pieces, period by period, with the clamps set, before you spread any " +
        "glue." in glue.stepTexts,
      glue.text(),
    )
  }
}
