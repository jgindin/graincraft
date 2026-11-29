package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.AppController
import com.jaygindin.graincraft.app.testutil.CompileCounter
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.cells
import com.jaygindin.graincraft.app.testutil.pixelGrid
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.design.Cell
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 900

/**
 * Painting example G on the canvas, the painting keys, and the pixel grid's resize and palette
 * fields. The helpers are in `PaintCanvasHost.kt`.
 */
@OptIn(ExperimentalTestApi::class)
class PaintingTest {
  @Test
  fun brushPaintsDraggedCells() = paintEditor { editor ->
    onNodeWithTag("palette-2").performScrollTo().performClick()
    // Across the first column of cells, from the first row to the fourth: four cells on screen.
    dragCells(editor, listOf(Cell(0, 0), Cell(0, 3)))
    assertEquals(listOf(2, 2, 2, 2), (0..3).map { cellOf(editor, 0, it) })
    assertEquals(0, cellOf(editor, 0, 4))
    assertEquals(0, cellOf(editor, 1, 0))
    // The stroke is one undo step.
    onNodeWithTag("editor-undo").performClick()
    awaitUntil { editor.viewModel.pixelGrid == PreviewExamples.g.pattern }
    assertFalse(editor.viewModel.state.value.canUndo)
  }

  @Test
  fun fillFloods() = paintEditor { editor ->
    onNodeWithTag("paint-fill").performClick()
    onNodeWithTag("palette-2").performScrollTo().performClick()
    // Row 4 (index 3) is all walnut; the fill stops at the maple rows either side.
    clickCell(editor, Cell(5, 3))
    assertEquals(List(8) { 2 }, (0..7).map { cellOf(editor, it, 3) })
    assertEquals(listOf(0, 1, 1, 0, 0, 2, 2, 0), (0..7).map { cellOf(editor, it, 1) })
    assertEquals(List(8) { 1 }, (0..7).map { cellOf(editor, it, 8) })
  }

  @Test
  fun pickSetsCurrent() = paintEditor { editor ->
    onNodeWithTag("paint-pick").performClick()
    clickCell(editor, Cell(5, 1))
    assertEquals(2, editor.viewModel.paintState.value.current)
    // Picking changes nothing in the design.
    assertFalse(editor.viewModel.state.value.canUndo)
  }

  @Test
  fun mirrorPaintsBoth() = paintEditor { editor ->
    onNodeWithTag("palette-2").performScrollTo().performClick()
    // Left-right on screen: the first row's cell and its reflection in the last row.
    onNodeWithTag("paint-mirror-lr").performClick()
    clickCell(editor, Cell(0, 0))
    assertEquals(2, cellOf(editor, 0, 9))
    assertEquals(0, cellOf(editor, 7, 0))
    // Both: the reflections in the last row, the last column and both.
    onNodeWithTag("paint-mirror-tb").performClick()
    clickCell(editor, Cell(1, 4))
    assertEquals(
      listOf(2, 2, 2, 2),
      listOf(
        cellOf(editor, 1, 4),
        cellOf(editor, 1, 5),
        cellOf(editor, 6, 4),
        cellOf(editor, 6, 5),
      ),
    )
    assertEquals(0, cellOf(editor, 2, 4))
  }

  @Test
  fun statusShowsPanelCount() = paintEditor { editor ->
    // Rows 1 and 5 are maple, 2 and 3 one panel (3 is 2 reversed), 4 walnut.
    assertEquals("8 × 10 cells · 1-1/2\" · 3 panels", textOf("paint-status"))
    onNodeWithTag("palette-2").performScrollTo().performClick()
    clickCell(editor, Cell(0, 0))
    awaitUntil { textOf("paint-status") == "8 × 10 cells · 1-1/2\" · 4 panels" }
  }

  /** Review Focus 1: a long, fast drag across the largest grid. */
  @Test
  fun longDragIsOneUndoStepAndOneCompile() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val compiles = CompileCounter()
      withEditor(blankGrid(96, 144), compile = compiles::compile) { editor ->
        assertEquals(1, compiles.count)
        onNodeWithTag("centre-paint").performClick()
        awaitTag("paint-canvas")
        onNodeWithTag("palette-1").performScrollTo().performClick()
        // Corner to corner in 24 moves, each jumping several cells, which the stroke fills in.
        dragCells(editor, (0..24).map { Cell(it * 95 / 24, it * 143 / 24) })
        val painted = editor.viewModel.pixelGrid.cells.count { it == 1 }
        assertTrue(painted >= 144, "$painted cells painted")
        assertEquals(1, cellOf(editor, 0, 0))
        assertEquals(1, cellOf(editor, 95, 143))

        awaitUntil { compiles.count == 2 }
        // Well past the debounce: nothing else compiles.
        Thread.sleep(SETTLE_MILLIS)
        assertEquals(2, compiles.count)

        onNodeWithTag("editor-undo").performClick()
        awaitUntil { editor.viewModel.pixelGrid.cells.all { it == 0 } }
        assertFalse(editor.viewModel.state.value.canUndo)
      }
    }

  @Test
  fun numberKeysChooseSpecies() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform()
      val controller = AppController()
      openInApp(platform, controller, PreviewExamples.g)
      onNodeWithTag("centre-paint").performClick()
      awaitTag("paint-canvas")
      val editor = controller.openEditor!!
      onNodeWithTag("paint-canvas").requestFocus().performKeyInput { pressKey(Key.Three) }
      awaitUntil { editor.paintState.value.current == 2 }
      onNodeWithTag("paint-canvas").performKeyInput { pressKey(Key.One) }
      awaitUntil { editor.paintState.value.current == 0 }
      // A palette entry the grid does not have is ignored.
      onNodeWithTag("paint-canvas").performKeyInput { pressKey(Key.Eight) }
      waitForIdle()
      assertEquals(0, editor.paintState.value.current)

      // Typed into a field, a number is the field's.
      onNodeWithTag("grid-rows").performScrollTo().requestFocus().performKeyInput {
        pressKey(Key.Two)
      }
      waitForIdle()
      assertEquals(0, editor.paintState.value.current)
    }

  @Test
  fun toolKeys() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform()
      val controller = AppController()
      openInApp(platform, controller, PreviewExamples.g)
      onNodeWithTag("centre-paint").performClick()
      awaitTag("paint-canvas")
      val editor = controller.openEditor!!
      val canvas = onNodeWithTag("paint-canvas").requestFocus()
      canvas.performKeyInput { pressKey(Key.F) }
      awaitUntil { editor.paintState.value.tool == PaintTool.FILL }
      canvas.performKeyInput { pressKey(Key.I) }
      awaitUntil { editor.paintState.value.tool == PaintTool.PICK }
      canvas.performKeyInput { pressKey(Key.B) }
      awaitUntil { editor.paintState.value.tool == PaintTool.BRUSH }

      // In the preview the keys do nothing.
      onNodeWithTag("centre-preview").performClick()
      awaitTag("preview-canvas")
      onNodeWithTag("preview-canvas").performKeyInput { pressKey(Key.F) }
      waitForIdle()
      assertEquals(PaintTool.BRUSH, editor.paintState.value.tool)
    }

  @Test
  fun resizeAsksWhenLosingPaint() = paintEditor { editor ->
    // Growing loses nothing, so it does not ask.
    onNodeWithTag("grid-rows").performScrollTo().performTextReplacement("12")
    onNodeWithTag("grid-rows").performImeAction()
    awaitUntil { editor.viewModel.pixelGrid.rows == 12 }
    onNodeWithTag("resize-confirm").assertDoesNotExist()

    // Four columns drop columns 5 to 8, which hold 16 painted cells.
    onNodeWithTag("grid-columns").performScrollTo().performTextReplacement("4")
    onNodeWithTag("grid-columns").performImeAction()
    awaitTag("resize-confirm")
    assertTrue("Remove 16 painted cells?" in allText())
    onNodeWithTag("resize-cancel").performClick()
    waitForIdle()
    assertEquals(8, editor.viewModel.pixelGrid.columns)
    assertEquals("8", textOf("grid-columns"))

    onNodeWithTag("grid-columns").performTextReplacement("4")
    onNodeWithTag("grid-columns").performImeAction()
    awaitTag("resize-confirm")
    onNodeWithTag("resize-confirm").performClick()
    awaitUntil { editor.viewModel.pixelGrid.columns == 4 }
    assertEquals(listOf("0110", "0220", "1111", "0000"), editor.viewModel.cells.subList(1, 5))
  }

  @Test
  fun removingUsedSpeciesAsksForReplacement() = paintEditor { editor ->
    onNodeWithTag("palette-remove-1").performScrollTo().performClick()
    awaitTag("replace-with-2")
    onNodeWithTag("replace-with-1").assertDoesNotExist()
    onNodeWithTag("replace-with-2").performClick()
    awaitUntil { editor.viewModel.pixelGrid.palette == listOf("hard-maple", "american-cherry") }
    // Walnut's cells are cherry now, which has moved to index 1.
    assertEquals("01100110", editor.viewModel.cells[1])
    assertEquals("11111111", editor.viewModel.cells[3])
  }

  private companion object {
    const val SETTLE_MILLIS = 600L
  }
}
