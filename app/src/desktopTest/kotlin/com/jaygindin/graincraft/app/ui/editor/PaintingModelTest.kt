package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.app.ui.library.sampleDesign
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Cell
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** The painting API of the editor view model: strokes, fills, picks, resizing, palette removal. */
class PaintingModelTest {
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
  fun aStrokeCompilesOnceAfterItEnds() = runTest {
    val vm =
      editor(
        gridDesign(
          *List(9) { "000000" }.toTypedArray(),
          palette = listOf("hard-maple", "black-walnut"),
        ),
      )
    vm.selectPaletteEntry(1)
    vm.beginStroke()
    vm.paintCells(listOf(Cell(0, 0)))
    advance(50)
    vm.paintCells(listOf(Cell(1, 0)))
    advance(100)
    // Less than the debounce since the last change: the compile still shows the unpainted board.
    assertEquals(List(9) { "000000" }, compiledCells(vm))
    vm.endStroke()
    advance(200)
    assertEquals(listOf("110000") + List(8) { "000000" }, compiledCells(vm))
  }

  private fun compiledCells(vm: EditorViewModel): List<String> {
    val grid =
      (vm.state.value.compile as com.jaygindin.graincraft.core.compile.CompileResult.Ok)
        .compiled
        .design
        .pattern as PatternSpec.PixelGrid
    return grid.cells.chunked(grid.columns).map { it.joinToString("") }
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
