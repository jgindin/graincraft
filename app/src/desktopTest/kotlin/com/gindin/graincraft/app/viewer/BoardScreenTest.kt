package com.gindin.graincraft.app.viewer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.core.design.Dimensions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class BoardScreenTest {
  private val broken = PreviewExamples.a.copy(finished = Dimensions(inch(0), inch(12), inch(1)))

  @Test
  fun aBoardOpensOnItsPreviewUnderItsName() =
    board(PreviewExamples.a) {
      onNodeWithTag("board-name").assertTextEquals("Example")
      onNodeWithTag("tab-preview").assertIsSelected()
      onNodeWithTag("preview-canvas").assertIsDisplayed()
    }

  @Test
  fun everyTabShowsItsContent() =
    board(oak) {
      open("build")
      onNodeWithTag("stage-1").assertIsDisplayed()
      open("lumber")
      onNodeWithTag("lumber-total").assertIsDisplayed()
      open("issues")
      onNodeWithTag("tab-issues-badge", useUnmergedTree = true).assertIsDisplayed()
      onNodeWithTag("compile-error").assertDoesNotExist()
    }

  @Test
  fun theLumberTabPlansFromTheRack() =
    board(PreviewExamples.a, pieces = PlanLumber.w) {
      open("lumber")
      onNodeWithTag("plan-piece-wal9").assertTextEquals("WAL 9", "1 strip · bin 2")
      onNodeWithTag("lumber-hard-maple-8").performScrollTo().assertIsDisplayed()
      onNodeWithTag("lumber-black-walnut-8").assertDoesNotExist()
      onNodeWithTag("plan-piece-wal14").performScrollTo().performClick()
      onNodeWithText("Rip 3 strips 1-1/2\" wide.").performScrollTo().assertIsDisplayed()
    }

  @Test
  fun printAndBackAreHandedOn() {
    var printed = 0
    var left = 0
    board(PreviewExamples.a, onBack = { left++ }, onPrint = { printed++ }) {
      onNodeWithTag("board-print").assertIsEnabled().performClick()
      onNodeWithTag("board-back").performClick()
      assertEquals(1 to 1, printed to left)
    }
  }

  @Test
  fun aBoardThatCannotBeBuiltSaysWhyAndCannotBePrinted() =
    board(broken) {
      onNodeWithTag("compile-error").assertIsDisplayed()
      onNodeWithTag("board-print").assertIsNotEnabled()
    }

  @Test
  fun thereIsNoBackBesideTheList() =
    board(PreviewExamples.a, onBack = null) { onNodeWithTag("board-back").assertDoesNotExist() }

  @Test
  fun nothingOnTheScreenEditsTheBoard() =
    board(PreviewExamples.a) {
      onNode(hasSetTextAction()).assertDoesNotExist()
      onNodeWithTag("editor-undo").assertDoesNotExist()
      onNodeWithText("Paint").assertDoesNotExist()
    }

  @Test
  fun theFinishAndDimensionsChoicesOutlastAVisitToAnotherTab() =
    board(PreviewExamples.a) {
      onNodeWithTag("editor-finish-oiled").performClick()
      onNodeWithTag("preview-dimensions-toggle").performClick()
      open("build")
      open("preview")
      onNodeWithTag("editor-finish-oiled").assertIsSelected()
      onNodeWithTag("preview-dimensions").assertDoesNotExist()
    }

  @Test
  fun oiledChangesOnlyHowTheBoardLooks() =
    board(PreviewExamples.a) {
      onNodeWithTag("editor-finish-oiled").performClick()
      onNodeWithTag("editor-finish-oiled").assertIsSelected()
    }

  /** An end-grain fit that misses the target, so the size label also names the target. */
  private val offTarget =
    PreviewExamples.a.copy(finished = Dimensions(inch(17, 7, 8), inch(12), inch(1, 1, 2)))

  @Test
  fun theSizeAndTheZoomButtonsDoNotCoverEachOther() {
    for (design in listOf(PreviewExamples.a, offTarget)) {
      board(design) {
        val label = onNodeWithTag("preview-dimensions").fetchSemanticsNode().boundsInRoot
        val button = onNodeWithTag("preview-zoom-out").fetchSemanticsNode().boundsInRoot
        assertTrue(label.bottom <= button.top || label.right <= button.left, "$label $button")
        assertTrue(label.left >= 0 && label.right <= PHONE_WIDTH, "$label")
      }
    }
  }

  @Test
  fun theFinishAndDimensionsControlsStayOffTheBoard() =
    board(PreviewExamples.a, onBack = null, width = 840, height = 800) {
      val canvas = onNodeWithTag("preview-canvas").fetchSemanticsNode().boundsInRoot
      for (tag in listOf("editor-finish-raw", "preview-dimensions-toggle")) {
        val control = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        assertTrue(control.bottom <= canvas.top, "$tag $control $canvas")
      }
    }
}
