package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.app.testutil.cells
import com.jaygindin.graincraft.app.testutil.gridDesign
import com.jaygindin.graincraft.app.testutil.painter
import com.jaygindin.graincraft.app.testutil.pixelGrid
import com.jaygindin.graincraft.core.design.PixelPicture
import com.jaygindin.graincraft.core.design.fitMotif
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Applying a ready-made picture to the pixel grid through the editor view model. */
class PicturesModelTest {
  @Test
  fun applyingAPictureReplacesTheGridAsOneUndoStep() = runTest {
    val vm = painter("12", "21")
    vm.applyMotif(PixelPicture.HEART.motif)
    val finished = vm.state.value.design.finished
    val heart = fitMotif(PixelPicture.HEART.motif, finished, listOf("a", "b", "c"))
    assertEquals(heart, vm.pixelGrid)
    // A second picture is a step of its own, so one undo brings the first back.
    vm.applyMotif(PixelPicture.STAR_OF_DAVID.motif)
    vm.undo()
    assertEquals(heart, vm.pixelGrid)
    vm.undo()
    assertEquals(listOf("12", "21"), vm.cells)
    assertFalse(vm.state.value.canUndo)
  }

  @Test
  fun applyingKeepsTheCurrentEntryWithinThePalette() = runTest {
    val vm = painter("12", "21")
    vm.selectPaletteEntry(2)
    vm.applyMotif(PixelPicture.DIAMONDS.motif)
    assertEquals(listOf("a", "b", "c"), vm.pixelGrid.palette)
    assertTrue(vm.paintState.value.current in 0..2)

    val single = painter("00", palette = listOf("hard-maple"))
    single.applyMotif(PixelPicture.HEART.motif)
    assertEquals(2, single.pixelGrid.palette.size)
    assertEquals("hard-maple", single.pixelGrid.palette[0])
    assertTrue(1 in single.pixelGrid.cells)
  }

  @Test
  fun applyingToABrokenGridDoesNothing() = runTest {
    // Cell 2 has no wood in a one-wood palette, so the grid fails pixelGridError.
    val vm = painter("12", "21", palette = listOf("a"))
    vm.applyMotif(PixelPicture.HEART.motif)
    assertEquals(listOf("12", "21"), vm.cells)
    assertFalse(vm.state.value.canUndo)
  }

  @Test
  fun applyingOnABoardOutsideTheSizeRangeDoesNothing() = runTest {
    // No picture fits a board 3" wide; the width field already shows why.
    val design = gridDesign("12", "21")
    val vm = editor(design.copy(finished = design.finished.copy(width = Length.inches(3))))
    vm.applyMotif(PixelPicture.ANCHOR.motif)
    assertEquals(listOf("12", "21"), vm.cells)
    assertFalse(vm.state.value.canUndo)
  }

  @Test
  fun applyingAPictureTooFineForTheBoardDoesNothing() = runTest {
    // 5" holds 20 quarter-inch columns; the 21-row star needs 23. The dialog disables its card.
    val design = gridDesign("12", "21")
    val vm = editor(design.copy(finished = design.finished.copy(width = Length.inches(5))))
    vm.applyMotif(PixelPicture.STAR_OF_DAVID.motif)
    assertEquals(listOf("12", "21"), vm.cells)
    assertFalse(vm.state.value.canUndo)
    vm.applyMotif(PixelPicture.HEART.motif)
    assertTrue(vm.state.value.canUndo)
  }
}
