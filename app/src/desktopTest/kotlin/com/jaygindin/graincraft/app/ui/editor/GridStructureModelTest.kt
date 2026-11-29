package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.app.testutil.cells
import com.jaygindin.graincraft.app.testutil.painter
import com.jaygindin.graincraft.app.testutil.pixelGrid
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.test.runTest

/** Resizing the pixel grid and removing palette entries through the editor view model. */
class GridStructureModelTest {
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
    val grid = vm.pixelGrid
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
    assertEquals(listOf("a", "c", "d"), vm.pixelGrid.palette)
    // The current entry was d, now at 2.
    assertEquals(2, vm.paintState.value.current)
    vm.undo()
    assertEquals(listOf("0123", "3210"), vm.cells)
    assertEquals(4, vm.pixelGrid.palette.size)
  }

  @Test
  fun removingTheLastPaletteEntryDoesNothing() = runTest {
    val vm = painter("00", palette = listOf("a"))
    vm.removePaletteEntry(0, 0)
    assertEquals(1, vm.pixelGrid.palette.size)
    assertFalse(vm.state.value.canUndo)
  }

  @Test
  fun addingAPaletteEntryIsOneUndoStepAndChoosesIt() = runTest {
    val vm = painter("01", palette = listOf("a", "b"))
    vm.addPaletteEntry("c")
    assertEquals(listOf("a", "b", "c"), vm.pixelGrid.palette)
    assertEquals(2, vm.paintState.value.current)
    vm.undo()
    assertEquals(listOf("a", "b"), vm.pixelGrid.palette)
    assertFalse(vm.state.value.canUndo)
  }

  @Test
  fun thePaletteHoldsEightDifferentWoods() = runTest {
    val vm = painter("0", palette = listOf("a"))
    vm.addPaletteEntry("a")
    assertEquals(listOf("a"), vm.pixelGrid.palette)
    for (id in listOf("b", "c", "d", "e", "f", "g", "h", "i")) vm.addPaletteEntry(id)
    assertEquals(listOf("a", "b", "c", "d", "e", "f", "g", "h"), vm.pixelGrid.palette)
  }
}
