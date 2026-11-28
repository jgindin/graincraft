package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.app.ui.library.sampleDesign
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** Resizing the pixel grid and removing palette entries through the editor view model. */
class GridStructureModelTest {
  private fun gridDesign(vararg rows: String, palette: List<String> = listOf("a", "b", "c")) =
    sampleDesign("d1", "Board")
      .copy(
        grainMode = GrainMode.END_GRAIN,
        pattern =
          PatternSpec.PixelGrid(
            rows[0].length,
            rows.size,
            palette,
            rows.flatMap { r -> r.map { it - '0' } },
          ),
      )

  private fun TestScope.painter(
    vararg rows: String,
    palette: List<String> = listOf("a", "b", "c"),
  ) = editor(gridDesign(*rows, palette = palette))

  private val EditorViewModel.cells: List<String>
    get() =
      (state.value.design.pattern as PatternSpec.PixelGrid).let { g ->
        g.cells.chunked(g.columns).map { it.joinToString("") }
      }

  private val EditorViewModel.design: BoardDesign
    get() = state.value.design

  @Test
  fun resizeKeepsTheTopLeftAsOneUndoStep() = runTest {
    val vm = painter("12", "21")
    vm.resizeGrid(3, 3)
    assertEquals(listOf("120", "210", "000"), vm.cells)
    vm.undo()
    assertEquals(listOf("12", "21"), vm.cells)
    assertFalse(vm.state.value.canUndo)
  }

  @Test
  fun resizeStaysInBoundsAndReportsLostPaint() = runTest {
    val vm = painter("12", "20")
    vm.resizeGrid(1000, 1000)
    val grid = vm.design.pattern as PatternSpec.PixelGrid
    assertEquals(144, grid.columns)
    assertEquals(144, grid.rows)
    assertEquals(2, painter("12", "20").paintedCellsLost(1, 1))
    assertEquals(0, painter("10", "00").paintedCellsLost(2, 2))
  }

  @Test
  fun removingAPaletteEntryKeepsEachCellsWood() = runTest {
    val vm = painter("0123", "3210", palette = listOf("a", "b", "c", "d"))
    vm.selectPaletteEntry(3)
    vm.removePaletteEntry(1, 2)
    assertEquals(listOf("0112", "2110"), vm.cells)
    assertEquals(listOf("a", "c", "d"), (vm.design.pattern as PatternSpec.PixelGrid).palette)
    // The current entry was d, now at 2.
    assertEquals(2, vm.paintState.value.current)
    vm.undo()
    assertEquals(listOf("0123", "3210"), vm.cells)
    assertEquals(4, (vm.design.pattern as PatternSpec.PixelGrid).palette.size)
  }

  @Test
  fun removingTheLastPaletteEntryDoesNothing() = runTest {
    val vm = painter("00", palette = listOf("a"))
    vm.removePaletteEntry(0, 0)
    assertEquals(1, (vm.design.pattern as PatternSpec.PixelGrid).palette.size)
    assertFalse(vm.state.value.canUndo)
  }
}
