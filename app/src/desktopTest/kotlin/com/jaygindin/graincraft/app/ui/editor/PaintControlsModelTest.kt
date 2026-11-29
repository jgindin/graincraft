package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.app.testutil.painter
import com.jaygindin.graincraft.app.ui.library.sampleDesign
import com.jaygindin.graincraft.core.design.Cell
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.test.runTest

/** Picking, choosing a tool or species, and painting where there is no pixel grid. */
class PaintControlsModelTest {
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
    val before = vm.state.value.design
    vm.beginStroke()
    vm.paintCells(listOf(Cell(0, 0)))
    vm.endStroke()
    vm.fill(Cell(0, 0))
    vm.resizeGrid(3, 3)
    vm.removePaletteEntry(0, 1)
    assertEquals(before, vm.state.value.design)
    assertFalse(vm.state.value.canUndo)
  }
}
