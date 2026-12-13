package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.testutil.pixelGrid
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.design.PixelPicture
import com.jaygindin.graincraft.core.design.fitMotif
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 900

/** The Pictures dialog, opened from the grid's settings and from the paint toolbar. */
@OptIn(ExperimentalTestApi::class)
class PicturesDialogTest {
  @Test
  fun thePicturesButtonInTheSettingsOpensTheDialogAndAppliesAPicture() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.g) { editor ->
        val design = editor.viewModel.state.value.design
        onNodeWithTag("grid-pictures").performScrollTo().performClick()
        awaitTag("pictures-dialog")
        onNodeWithTag("picture-anchor").performScrollTo().performClick()
        onNodeWithTag("pictures-apply").performClick()
        waitForIdle()
        onNodeWithTag("pictures-dialog").assertDoesNotExist()
        val palette = listOf("hard-maple", "black-walnut", "american-cherry")
        val expected = fitMotif(PixelPicture.ANCHOR.motif, design.finished, palette)
        awaitUntil { editor.viewModel.pixelGrid == expected }
      }
    }

  @Test
  fun thePaintToolbarOpensTheSameDialog() = paintEditor {
    // Labelled and set apart at the toolbar's end, so it doesn't read as a third mirror.
    onNodeWithTag("paint-pictures").assertTextEquals("Pictures…")
    val mirrorEnd = onNodeWithTag("paint-mirror-tb").getBoundsInRoot().right
    assertTrue(onNodeWithTag("paint-pictures").getBoundsInRoot().left - mirrorEnd > 24.dp)
    onNodeWithTag("paint-pictures").performClick()
    awaitTag("pictures-dialog")
    PixelPicture.entries.forEach { onNodeWithTag("picture-${it.name.lowercase()}").assertExists() }
  }

  @Test
  fun applyIsDisabledUntilACardIsChosenAndCancelChangesNothing() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.g) { editor ->
        val before = editor.viewModel.pixelGrid
        onNodeWithTag("grid-pictures").performScrollTo().performClick()
        awaitTag("pictures-dialog")
        onNodeWithTag("pictures-apply").assertIsNotEnabled()
        onNodeWithTag("picture-heart").performScrollTo().performClick()
        onNodeWithTag("pictures-apply").assertIsEnabled()
        onNodeWithTag("pictures-cancel").performClick()
        waitForIdle()
        onNodeWithTag("pictures-dialog").assertDoesNotExist()
        assertEquals(before, editor.viewModel.pixelGrid)
        assertTrue(!editor.viewModel.state.value.canUndo)
      }
    }

  @Test
  fun theDialogSaysItReplacesThePainting() = paintEditor {
    onNodeWithTag("paint-pictures").performClick()
    awaitTag("pictures-dialog")
    assertTrue("replaces" in allText())
  }

  @Test
  fun bothPicturesButtonsAreDisabledOnABoardOutsideTheSizeRange() {
    val g = PreviewExamples.g
    val narrow = g.copy(finished = g.finished.copy(width = Length.inches(3)))
    paintEditor(narrow) {
      onNodeWithTag("paint-pictures").assertIsNotEnabled()
      onNodeWithTag("grid-pictures").performScrollTo().assertIsNotEnabled()
    }
  }
}
