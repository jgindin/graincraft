package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.pixelGrid
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.design.Cell
import kotlin.test.Test
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 900

/** Switching to paint mode, hovering a cell, and removing a wood no cell uses. */
@OptIn(ExperimentalTestApi::class)
class PaintModeTest {
  @Test
  fun hoverNamesTheCell() = paintEditor { editor ->
    val point = cellCentre(editor, Cell(5, 1))
    onNodeWithTag("paint-canvas").performMouseInput { moveTo(point) }
    awaitUntil { textOf("paint-hover") == "Row 2, column 6: American Cherry" }
  }

  @Test
  fun previewAndPaintSwitch() = paintEditor {
    // The canvas shows the length left to right, so Columns count down it and Rows across it.
    assertTrue("Across the width\n1 to 144" in allText())
    assertTrue("Along the length\n1 to 144" in allText())
    onNodeWithTag("preview-canvas").assertDoesNotExist()
    onNodeWithTag("centre-preview").performClick()
    awaitTag("preview-canvas")
    onNodeWithTag("paint-canvas").assertDoesNotExist()
    onNodeWithTag("grid-edit-picture").performScrollTo().performClick()
    awaitTag("paint-canvas")
  }

  @Test
  fun otherPatternsHaveNoPaintMode() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.a) {
        onNodeWithTag("centre-paint").assertDoesNotExist()
        onNodeWithTag("preview-canvas").assertExists()
      }
    }

  @Test
  fun removingAnUnusedSpeciesDoesNotAsk() = paintEditor { editor ->
    onNodeWithTag("palette-add").performScrollTo().performClick()
    onNodeWithTag("palette-add-african-padauk").performClick()
    awaitUntil { editor.viewModel.pixelGrid.palette.size == 4 }
    onNodeWithTag("palette-remove-3").performScrollTo().performClick()
    awaitUntil { editor.viewModel.pixelGrid.palette.size == 3 }
    onNodeWithTag("replace-cancel").assertDoesNotExist()
  }

  /**
   * The grid shrinks under a resting pointer (Ctrl+Z, here straight on the view model so no click
   * moves the pointer): the band never names a cell the grid no longer has, nor another's wood.
   */
  @Test
  fun hoverForgetsACellThatUndoRemoves() = paintEditor { editor ->
    runOnIdle { editor.viewModel.resizeGrid(8, 12) }
    awaitUntil { editor.viewModel.pixelGrid.rows == 12 }
    val point = cellCentre(editor, Cell(5, 11))
    onNodeWithTag("paint-canvas").performMouseInput { moveTo(point) }
    awaitUntil { textOf("paint-hover") == "Row 12, column 6: Hard Maple" }

    runOnIdle { editor.viewModel.undo() }
    awaitUntil { editor.viewModel.pixelGrid.rows == 10 }
    assertHoverMatches(editor, point)
  }

  @Test
  fun hoverForgetsACellThatAResizeRemoves() = paintEditor { editor ->
    val point = cellCentre(editor, Cell(7, 0))
    onNodeWithTag("paint-canvas").performMouseInput { moveTo(point) }
    awaitUntil { textOf("paint-hover") == "Row 1, column 8: Hard Maple" }

    runOnIdle { editor.viewModel.resizeGrid(4, 10) }
    awaitUntil { editor.viewModel.pixelGrid.columns == 4 }
    assertHoverMatches(editor, point)
  }
}
