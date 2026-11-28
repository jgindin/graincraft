package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.app.ui.library.sampleDesign
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Cell
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** Picking, choosing a tool or species, and painting where there is no pixel grid. */
class PaintControlsModelTest {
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
  fun pickChangesOnlyThePaintState() = runTest {
    val vm = painter("012")
    vm.pick(Cell(2, 0))
    assertEquals(2, vm.paintState.value.current)
    assertFalse(vm.state.value.canUndo)
    vm.pick(Cell(9, 9))
    assertEquals(2, vm.paintState.value.current)
  }

  @Test
  fun toolAndPaletteSelection() = runTest {
    val vm = painter("012")
    vm.selectTool(PaintTool.FILL)
    assertEquals(PaintTool.FILL, vm.paintState.value.tool)
    vm.selectPaletteEntry(7)
    assertEquals(0, vm.paintState.value.current)
  }

  @Test
  fun anotherPatternIsLeftAlone() = runTest {
    val vm = editor(sampleDesign("d1", "Board"))
    val before = vm.design
    vm.beginStroke()
    vm.paintCells(listOf(Cell(0, 0)))
    vm.endStroke()
    vm.fill(Cell(0, 0))
    vm.resizeGrid(3, 3)
    vm.removePaletteEntry(0, 1)
    assertEquals(before, vm.design)
    assertFalse(vm.state.value.canUndo)
  }
}
