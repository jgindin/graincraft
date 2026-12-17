package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.Examples.inch
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.fabrication.cutListOf
import com.jaygindin.graincraft.core.fabrication.lumber
import com.jaygindin.graincraft.core.patterns.build
import com.jaygindin.graincraft.core.patterns.run
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The lists that are tables: the parts to mill, chaotic rows, painted panels and column slides. */
class ListTablesTest {
  private fun stages(design: BoardDesign, profile: ShopProfile = ShopProfile()): List<Stage> {
    val result = build(design.grainMode, design.finished, design.pattern, profile)
    val parts = cutListOf(result.recipe, profile)
    return planStages(
      design,
      run(result),
      parts,
      lumber(parts, profile),
      Woods(emptyList()),
      profile,
      Examples.fmt,
    )
  }

  private fun List<Stage>.tables(kind: StageKind): List<StageStep.Table> = filter {
    it.kind == kind
  }
    .flatMap { it.steps }
    .filterIsInstance<StageStep.Table>()

  @Test
  fun millListIsATable() {
    val mill = stages(Examples.a).single { it.kind == StageKind.BUY_AND_MILL }
    assertTrue(mill.steps[0] is StageStep.Text && mill.steps[1] is StageStep.Text)
    assertTrue(mill.stepTexts.first().startsWith("Buy "), mill.stepTexts.toString())
    assertTrue(mill.stepTexts[mill.steps.lastIndex - 1].startsWith("That is "))
    val table = mill.steps.last() as StageStep.Table
    assertEquals("Mill these parts:", table.intro)
    assertEquals(listOf("Parts", "Wood", "Size", "For", "How"), table.columns)
    assertEquals(
      listOf(
        "1",
        "Black Walnut",
        """1-5/8" × 1-9/16" × 23"""",
        "panel 1A",
        "Plane 8/4 stock to 1-5/8\", then rip to 1-9/16\".",
      ),
      table.rows.first(),
    )
  }

  @Test
  fun aPartWithNoThickEnoughStockSaysSoAndALaminatedOneFaceGlues() {
    val padauk =
      Examples.design(
        GrainMode.EDGE_GRAIN,
        Examples.b.finished,
        PatternSpec.Stripes(
          listOf(Strip("african-padauk", inch(4)), Strip("hard-maple", inch(4, 1, 4))),
        ),
      )
    val table = stages(padauk).tables(StageKind.BUY_AND_MILL).single()
    assertEquals(
      listOf(
        "2",
        "African Padauk",
        """2-1/16" × 1-5/16" × 18"""",
        "panel 1",
        "No stock is that thick: laminate it from thinner boards or buy thicker stock. " +
          "Face-glue in pairs.",
      ),
      table.rows.first(),
    )
  }

  @Test
  fun aSinglePartStaysASentence() {
    val one =
      Examples.design(
        GrainMode.EDGE_GRAIN,
        Examples.b.finished,
        PatternSpec.Stripes(listOf(Strip("hard-maple", inch(4)))),
      )
    val mill = stages(one).single { it.kind == StageKind.BUY_AND_MILL }
    assertTrue(mill.steps.none { it is StageStep.Table }, mill.stepTexts.toString())
    assertTrue(
      mill.stepTexts.any { it.startsWith("Mill 2 Hard Maple parts ") },
      mill.stepTexts.toString(),
    )
  }

  @Test
  fun chaoticRowsAreATable() {
    val arrange = stages(Examples.h).single { it.kind == StageKind.ARRANGE_AND_GLUE }
    val table = arrange.steps.filterIsInstance<StageStep.Table>().single()
    assertEquals(listOf("Row", "Turned", "Shift"), table.columns)
    assertEquals(listOf("1", "No", "1/2\" right"), table.rows[0])
    assertEquals(listOf("2", "Yes, 180°", "15/16\" left"), table.rows[1])
    assertEquals(8, table.rows.size)
    val lay = arrange.steps.indexOfFirst { it.plainText().startsWith("Lay the rows in order") }
    assertTrue(lay >= 0 && arrange.steps.indexOf(table) > lay)
  }

  @Test
  fun anUnshiftedChaoticRowIsCentredInItsCell() {
    val still = (Examples.h.pattern as PatternSpec.Chaotic).copy(maxShift = inch(0))
    val table = stages(Examples.h.copy(pattern = still)).tables(StageKind.ARRANGE_AND_GLUE).single()
    assertEquals(listOf("1", "No", "centred"), table.rows[0])
  }

  @Test
  fun chevronSlidesAreATable() {
    val table = stages(Examples.e).tables(StageKind.ARRANGE_AND_GLUE).single()
    assertEquals(
      "Column 1 stays put. Line up the tips of the columns' first ends, then slide each along its length, away from " +
        "those ends, so its first stripe meets the column before's at the seam:",
      table.intro,
    )
    assertEquals(listOf("Column", "Slide"), table.columns)
    assertEquals(listOf("2", "43/64\" (0.672\")"), table.rows.first())
    assertEquals((2..8).map { "$it" }, table.rows.map { it[0] })
  }

  @Test
  fun pixelPanelsAreATable() {
    val table = stages(Examples.g).tables(StageKind.ARRANGE_AND_GLUE).single()
    assertEquals(listOf("Panel", "Rows", "Turned 180°"), table.columns)
    assertEquals(
      listOf(
        listOf("1", "1, 5, 6, 10", "—"),
        listOf("2", "2, 3, 7, 8", "3, 8"),
        listOf("3", "4, 9", "—"),
      ),
      table.rows,
    )
  }

  private fun List<Stage>.arrange(): Stage = single { it.kind == StageKind.ARRANGE_AND_GLUE }

  @Test
  fun aSingleChaoticRowIsASentence() {
    // The shortest board is one row of the tallest height.
    val pattern = (Examples.h.pattern as PatternSpec.Chaotic).copy(rowHeight = inch(6))
    val one =
      Examples.h.copy(pattern = pattern, finished = Examples.h.finished.copy(length = inch(6)))
    // The saw must cut a whole row's depth, which the default saw cannot.
    val arrange = stages(one, ShopProfile(maxCutDepth = inch(6))).arrange()
    assertTrue(arrange.steps.none { it is StageStep.Table }, arrange.stepTexts.toString())
    assertTrue(arrange.stepTexts.any { it.startsWith("Row 1: ") }, arrange.stepTexts.toString())
  }

  @Test
  fun aPixelGridOfOnePanelIsASentence() {
    val grid = Examples.g.pattern as PatternSpec.PixelGrid
    // Rows 1 and 2 are alike and row 3 is their mirror image, so one panel makes all of them, one
    // row turned, and the rows do not alternate.
    val asymmetric = listOf(0, 0, 1, 1, 1, 2, 2, 0)
    val rows = listOf(asymmetric, asymmetric, asymmetric.reversed())
    val one =
      Examples.g.copy(pattern = grid.copy(cells = List(grid.rows) { rows[it % 3] }.flatten()))
    val arrange = stages(one).arrange()
    assertTrue(arrange.steps.none { it is StageStep.Table }, arrange.stepTexts.toString())
    assertTrue(
      arrange.stepTexts.any { it.startsWith("Take every row's slices from panel 1: rows 1, 2") },
      arrange.stepTexts.toString(),
    )
  }

  @Test
  fun aTwoColumnChevronSlidesOneColumnInASentence() {
    val pattern = (Examples.e.pattern as PatternSpec.Chevron).copy(targetColumn = inch(2))
    val two =
      Examples.e.copy(pattern = pattern, finished = Examples.e.finished.copy(width = inch(4)))
    val glue = stages(two).filter { it.kind == StageKind.ARRANGE_AND_GLUE }[1]
    assertTrue(glue.steps.none { it is StageStep.Table }, glue.stepTexts.toString())
    assertTrue(
      glue.stepTexts.any { it.startsWith("Column 1 stays put. Line up") && "column 2" in it },
      glue.stepTexts.toString(),
    )
  }
}
