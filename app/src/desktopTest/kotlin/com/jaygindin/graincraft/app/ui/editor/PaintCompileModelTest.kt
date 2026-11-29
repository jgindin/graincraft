package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.app.testutil.CompileCounter
import com.jaygindin.graincraft.app.testutil.cells
import com.jaygindin.graincraft.app.testutil.painter
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.design.Cell
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

/** When painting compiles: once after a stroke that changed the grid, never during one. */
class PaintCompileModelTest {
  @Test
  fun aStrokeCompilesOnceAfterItEnds() = runTest {
    val compiles = CompileCounter()
    val vm =
      painter(
        *List(9) { "000000" }.toTypedArray(),
        palette = listOf("hard-maple", "black-walnut"),
        compiles = compiles,
      )
    assertEquals(1, compiles.count) // on open
    vm.selectPaletteEntry(1)
    vm.beginStroke()
    vm.paintCells(listOf(Cell(0, 0)))
    advance(50)
    vm.paintCells(listOf(Cell(1, 0)))
    // Far longer than the debounce: a stroke in progress never compiles, however slow it is.
    advance(1_000)
    assertEquals(1, compiles.count)
    assertEquals(List(9) { "000000" }, compiledCells(vm))
    vm.endStroke()
    advance(200)
    assertEquals(2, compiles.count)
    assertEquals(listOf("110000") + List(8) { "000000" }, compiledCells(vm))
    advance(1_000)
    assertEquals(2, compiles.count)
  }

  @Test
  fun aStrokeThatChangesNothingDoesNotCompile() = runTest {
    val compiles = CompileCounter()
    val vm = painter("01", palette = listOf("hard-maple", "black-walnut"), compiles = compiles)
    vm.selectPaletteEntry(1)
    vm.beginStroke()
    // Time passes between press and release, so the editor sees the stroke start and end.
    advance(50)
    vm.paintCells(listOf(Cell(1, 0)))
    vm.endStroke()
    advance(1_000)
    assertEquals(1, compiles.count)
  }

  private fun compiledCells(vm: EditorViewModel): List<String> {
    val grid =
      (vm.state.value.compile as CompileResult.Ok).compiled.design.pattern as PatternSpec.PixelGrid
    return grid.cells.chunked(grid.columns).map { it.joinToString("") }
  }
}
