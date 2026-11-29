package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.app.testutil.cells
import com.jaygindin.graincraft.app.testutil.painter
import com.jaygindin.graincraft.app.testutil.pixelGrid
import com.jaygindin.graincraft.core.design.Cell
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** The painting API of the editor view model: strokes, fills, picks, resizing, palette removal. */
class PaintingModelTest {
  @Test
  fun strokeIsOneUndoStep() = runTest {
    val vm = painter("000", "000")
    vm.selectPaletteEntry(1)
    vm.beginStroke()
    assertTrue(vm.paintState.value.painting)
    vm.paintCells(listOf(Cell(0, 0)))
    vm.paintCells(listOf(Cell(1, 0)))
    vm.paintCells(listOf(Cell(2, 1)))
    vm.endStroke()
    assertFalse(vm.paintState.value.painting)
    assertEquals(listOf("110", "001"), vm.cells)

    vm.undo()
    assertEquals(listOf("000", "000"), vm.cells)
    assertFalse(vm.state.value.canUndo)
    vm.redo()
    assertEquals(listOf("110", "001"), vm.cells)
  }

  @Test
  fun twoStrokesAreTwoUndoSteps() = runTest {
    val vm = painter("000")
    vm.selectPaletteEntry(1)
    vm.beginStroke()
    vm.paintCells(listOf(Cell(0, 0)))
    vm.endStroke()
    vm.beginStroke()
    vm.paintCells(listOf(Cell(1, 0)))
    vm.endStroke()
    vm.undo()
    assertEquals(listOf("100"), vm.cells)
    vm.undo()
    assertEquals(listOf("000"), vm.cells)
  }

  @Test
  fun fillIgnoresTheMirrorToggles() = runTest {
    val vm = painter("1100", "1000", "0000")
    vm.selectPaletteEntry(2)
    vm.setMirror(leftRight = true, topBottom = true)
    // The corner's reflections are in the other region, which a mirrored fill would flood too.
    vm.fill(Cell(0, 0))
    assertEquals(listOf("2200", "2000", "0000"), vm.cells)
  }

  @Test
  fun undoKeepsTheCurrentEntryInThePalette() = runTest {
    val vm = painter("01", palette = listOf("a", "b"))
    vm.addPaletteEntry("c")
    assertEquals(2, vm.paintState.value.current)
    vm.undo()
    // The palette is back to two entries, so painting with the third would do nothing.
    assertEquals(1, vm.paintState.value.current)
    vm.beginStroke()
    vm.paintCells(listOf(Cell(0, 0)))
    vm.endStroke()
    assertEquals(listOf("11"), vm.cells)
  }

  @Test
  fun redoAndPaletteChangesKeepTheCurrentEntryInThePalette() = runTest {
    val vm = painter("012", palette = listOf("a", "b", "c"))
    vm.selectPaletteEntry(2)
    vm.removePaletteEntry(2, 0)
    assertEquals(0, vm.paintState.value.current)
    vm.undo()
    vm.selectPaletteEntry(2)
    vm.redo()
    assertEquals(1, vm.paintState.value.current)
    // Another pattern's edit that shrinks the palette, such as applying suggested woods.
    vm.edit { it.copy(pattern = vm.pixelGrid.copy(palette = listOf("a"), cells = listOf(0, 0, 0))) }
    assertEquals(0, vm.paintState.value.current)
  }

  @Test
  fun paintingWithTheMirrorTogglesPaintsTheReflections() = runTest {
    val vm = painter("0000", "0000", "0000")
    vm.selectPaletteEntry(2)
    vm.setMirror(leftRight = true, topBottom = true)
    vm.beginStroke()
    vm.paintCells(listOf(Cell(0, 0)))
    vm.endStroke()
    assertEquals(listOf("2002", "0000", "2002"), vm.cells)
    vm.undo()
    assertEquals(listOf("0000", "0000", "0000"), vm.cells)
  }

  /**
   * The rows lie along the board's length, left to right as the preview and the canvas show it, so
   * the left-right mirror reflects a cell into the last row and top-bottom into the last column.
   */
  @Test
  fun theMirrorsReflectAsTheBoardIsShown() = runTest {
    val vm = painter("000", "000", "000", "000")
    vm.selectPaletteEntry(1)
    vm.setMirror(leftRight = true, topBottom = false)
    vm.beginStroke()
    vm.paintCells(listOf(Cell(0, 0)))
    vm.endStroke()
    assertEquals(listOf("100", "000", "000", "100"), vm.cells)
    vm.setMirror(leftRight = false, topBottom = true)
    vm.selectPaletteEntry(2)
    vm.beginStroke()
    vm.paintCells(listOf(Cell(0, 1)))
    vm.endStroke()
    assertEquals(listOf("100", "202", "000", "100"), vm.cells)
  }

  @Test
  fun paintingTheColourACellHasRecordsNothing() = runTest {
    val vm = painter("01")
    vm.selectPaletteEntry(1)
    vm.beginStroke()
    vm.paintCells(listOf(Cell(1, 0)))
    vm.endStroke()
    assertFalse(vm.state.value.canUndo)
  }

  @Test
  fun cellsOutsideTheGridAreIgnored() = runTest {
    val vm = painter("00")
    vm.selectPaletteEntry(1)
    vm.beginStroke()
    vm.paintCells(listOf(Cell(5, 0), Cell(0, -1), Cell(0, 0)))
    vm.endStroke()
    assertEquals(listOf("10"), vm.cells)
  }

  @Test
  fun fillIsOneUndoStep() = runTest {
    val vm = painter("001", "001", "111")
    vm.selectPaletteEntry(2)
    vm.fill(Cell(0, 0))
    assertEquals(listOf("221", "221", "111"), vm.cells)
    vm.undo()
    assertEquals(listOf("001", "001", "111"), vm.cells)
    assertFalse(vm.state.value.canUndo)
  }
}
