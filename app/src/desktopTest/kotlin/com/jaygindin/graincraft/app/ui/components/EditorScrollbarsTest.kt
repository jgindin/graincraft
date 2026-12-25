package com.jaygindin.graincraft.app.ui.components

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.ui.editor.withEditor
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test

/** The editor's panes, tabs and dialogs that scroll up and down show a scrollbar. */
@OptIn(ExperimentalTestApi::class)
class EditorScrollbarsTest {
  private fun inEditor(block: ComposeUiTest.() -> Unit) =
    runDesktopComposeUiTest(1280, 800) { withEditor(PreviewExamples.b) { block() } }

  @Test
  fun theDesignPaneHasAScrollbar() = inEditor { onNodeWithTag("design-scrollbar").assertExists() }

  @Test
  fun theBuildTabHasAScrollbar() = inEditor {
    onNodeWithTag("tab-build").performClick()
    onNodeWithTag("build-scrollbar").assertExists()
  }

  @Test
  fun theLumberTabHasAScrollbar() = inEditor {
    onNodeWithTag("tab-lumber").performClick()
    onNodeWithTag("lumber-scrollbar").assertExists()
  }

  @Test
  fun theIssuesTabHasAScrollbar() = inEditor {
    onNodeWithTag("tab-issues").performClick()
    onNodeWithTag("issues-scrollbar").assertExists()
  }

  @Test
  fun thePatternPickerHasAScrollbar() = inEditor {
    onNodeWithTag("pattern-change").performClick()
    onNodeWithTag("pattern-scrollbar").assertExists()
  }

  @Test
  fun theSuggestWoodsDialogHasAScrollbar() = inEditor {
    onNodeWithTag("suggest-woods").performScrollTo().performClick()
    onNodeWithTag("suggest-scrollbar").assertExists()
  }

  @Test
  fun thePicturesDialogHasAScrollbar() =
    runDesktopComposeUiTest(1280, 800) {
      withEditor(PreviewExamples.g) {
        onNodeWithTag("grid-pictures").performScrollTo().performClick()
        onNodeWithTag("pictures-scrollbar").assertExists()
      }
    }
}
