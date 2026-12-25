package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.ui.editor.Finish
import kotlin.test.Test

private const val HOLD_MILLIS = 1_000L

/** Fingers on the preview, on the board and in the window that [BoardPreviewTest] describes. */
@OptIn(ExperimentalTestApi::class)
class BoardPreviewTouchTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val corner = Offset(87.5f, 87.5f)

  private fun preview(check: ComposeUiTest.() -> Unit) =
    runDesktopComposeUiTest(1000, 772) {
      setContent {
        PreviewHost {
          BoardPreview(
            layout = a.layout,
            woods = PreviewExamples.woods,
            finish = Finish.RAW,
            edges = a.design.edges,
            target = a.design.finished,
            showDimensions = false,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
      waitForIdle()
      check()
    }

  private fun ComposeUiTest.pressAndHold(at: Offset) {
    onNodeWithTag("preview-canvas").performTouchInput {
      down(at)
      advanceEventTime(HOLD_MILLIS)
      move()
    }
    mainClock.advanceTimeBy(HOLD_MILLIS)
    waitForIdle()
  }

  private fun ComposeUiTest.lift() {
    onNodeWithTag("preview-canvas").performTouchInput { up() }
    waitForIdle()
  }

  private fun ComposeUiTest.assertTooltip(text: String) =
    onNodeWithTag("preview-tooltip", useUnmergedTree = true).assertTextEquals(text)

  private fun ComposeUiTest.assertNoTooltip() =
    onNodeWithTag("preview-tooltip", useUnmergedTree = true).assertDoesNotExist()

  @Test
  fun pressingAndHoldingNamesThePiece() = preview {
    pressAndHold(corner)
    assertTooltip("Black Walnut · strip 1 · slice 1")
  }

  @Test
  fun tooltipGoesAwayWhenTheFingerLifts() = preview {
    pressAndHold(corner)
    lift()
    assertNoTooltip()
  }

  @Test
  fun aTouchThatIsNotHeldNamesNothing() = preview {
    onNodeWithTag("preview-canvas").performTouchInput { down(corner) }
    waitForIdle()
    assertNoTooltip()
  }

  @Test
  fun oneFingerPansTheBoard() = preview {
    onNodeWithTag("preview-canvas").performTouchInput {
      down(Offset(400f, 400f))
      repeat(3) { moveBy(Offset(-25f, 0f)) }
      up()
    }
    waitForIdle()
    // Panned 1-1/2" to the left, the point is over the second row, as with a mouse drag.
    pressAndHold(corner)
    assertTooltip("Hard Maple · strip 8 · slice 2")
  }

  @Test
  fun pinchingZoomsAboutTheFingers() = preview {
    onNodeWithTag("preview-canvas").performTouchInput {
      pinch(
        start0 = corner - Offset(20f, 0f),
        end0 = corner - Offset(80f, 0f),
        start1 = corner + Offset(20f, 0f),
        end1 = corner + Offset(80f, 0f),
      )
    }
    waitForIdle()
    // The point between the fingers stays put, and its cell now reaches the next cell's place.
    pressAndHold(corner)
    assertTooltip("Black Walnut · strip 1 · slice 1")
    lift()
    pressAndHold(corner + Offset(75f, 0f))
    assertTooltip("Black Walnut · strip 1 · slice 1")
  }
}
