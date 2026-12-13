package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.jaygindin.graincraft.app.testutil.pixelGrid
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.design.Motif
import com.jaygindin.graincraft.core.design.fitMotif
import com.jaygindin.graincraft.core.design.initialsAndHeartMotif
import com.jaygindin.graincraft.core.design.initialsMotif
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WIDE = 1400
private const val TALL = 900

/** The Initials and Initials and a heart cards in the Pictures dialog. */
@OptIn(ExperimentalTestApi::class)
class InitialsCardsTest {
  private fun picturesDialog(block: ComposeUiTest.(LiveEditor) -> Unit) =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.g) { editor ->
        onNodeWithTag("grid-pictures").performScrollTo().performClick()
        awaitTag("pictures-dialog")
        block(editor)
      }
    }

  /** Applies the selected card and waits for the grid to become [motif] fitted to the board. */
  private fun ComposeUiTest.applyAndExpect(editor: LiveEditor, motif: Motif) {
    val state = editor.viewModel.state.value
    val expected = fitMotif(motif, state.design.finished, editor.viewModel.pixelGrid.palette)
    onNodeWithTag("pictures-apply").assertIsEnabled().performClick()
    waitForIdle()
    onNodeWithTag("pictures-dialog").assertDoesNotExist()
    awaitUntil { editor.viewModel.pixelGrid == expected }
  }

  /** The text in the field tagged [tag], without its label. */
  private fun ComposeUiTest.typed(tag: String): String =
    onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

  @Test
  fun typingInitialsShowsThemAndAppliesThem() = picturesDialog { editor ->
    onNodeWithTag("picture-initials-text").performScrollTo().performTextInput("jg")
    assertEquals("JG", typed("picture-initials-text"))
    onNodeWithTag("picture-initials").assertIsSelected()
    applyAndExpect(editor, initialsMotif("JG")!!)
  }

  @Test
  fun initialsKeepOnlyThreeLetters() = picturesDialog {
    onNodeWithTag("picture-initials-text").performScrollTo().performTextInput("ab1cd")
    assertEquals("ABC", typed("picture-initials-text"))
  }

  @Test
  fun theInitialsCardCannotBeAppliedEmpty() = picturesDialog {
    onNodeWithTag("picture-initials").performScrollTo().performClick()
    onNodeWithTag("picture-initials").assertIsSelected()
    onNodeWithTag("pictures-apply").assertIsNotEnabled()
  }

  @Test
  fun initialsAndAHeartNeedsBothLetters() = picturesDialog { editor ->
    onNodeWithTag("picture-heart-first").performScrollTo().performTextInput("j")
    onNodeWithTag("picture-initials-heart").assertIsSelected()
    onNodeWithTag("pictures-apply").assertIsNotEnabled()
    onNodeWithTag("picture-heart-second").performScrollTo().performTextInput("g")
    applyAndExpect(editor, initialsAndHeartMotif("J", "G")!!)
  }

  @Test
  fun aOneLetterFieldTakesTheNewestLetter() = picturesDialog {
    onNodeWithTag("picture-heart-first").performScrollTo().performTextInput("j")
    onNodeWithTag("picture-heart-first").performTextInput("k1")
    assertEquals("K", typed("picture-heart-first"))
  }

  @Test
  fun everyTypedFieldShowsWithoutScrollingAtTheScreenshotSize() =
    runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
      withEditor(PreviewExamples.g) {
        onNodeWithTag("grid-pictures").performScrollTo().performClick()
        awaitTag("pictures-dialog")
        listOf("picture-initials-text", "picture-heart-first", "picture-heart-second").forEach {
          onNodeWithTag(it).assertIsDisplayed()
        }
      }
    }
}
