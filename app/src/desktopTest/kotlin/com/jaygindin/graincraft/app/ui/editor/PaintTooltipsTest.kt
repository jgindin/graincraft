package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import kotlin.test.Test

/** Hovering each paint control says what it does, with its key where it has one. */
@OptIn(ExperimentalTestApi::class)
class PaintTooltipsTest {
  private fun ComposeUiTest.assertHoverSays(tag: String, text: String) {
    onNodeWithTag(tag).performMouseInput { moveTo(center) }
    waitUntil(timeoutMillis = 5_000) {
      onAllNodes(androidx.compose.ui.test.hasTestTag("$tag-tooltip"), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isNotEmpty()
    }
    onNodeWithTag("$tag-tooltip", useUnmergedTree = true).assertTextEquals(text)
    onNodeWithTag(tag).performMouseInput { exit() }
  }

  @Test
  fun theToolsNameTheirKeys() = paintEditor {
    assertHoverSays("paint-brush", "Paint cells one at a time or by dragging (B)")
    assertHoverSays("paint-fill", "Fill the connected cells of one wood (F)")
    assertHoverSays("paint-pick", "Pick the wood of a cell to paint with (I)")
  }

  @Test
  fun theMirrorsSayWhatTheyDo() = paintEditor {
    assertHoverSays("paint-mirror-lr", "Mirror left and right: paint the matching cell too")
    assertHoverSays("paint-mirror-tb", "Mirror top and bottom: paint the matching cell too")
  }

  @Test
  fun picturesAndTheZoomButtonsSayWhatTheyDo() = paintEditor {
    assertHoverSays("paint-pictures", "Start from a ready-made picture")
    assertHoverSays("preview-zoom-out", "Zoom out")
    assertHoverSays("preview-zoom-in", "Zoom in")
    assertHoverSays("preview-fit", "Fit the board to the view")
  }
}
