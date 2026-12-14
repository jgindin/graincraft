package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.jaygindin.graincraft.app.testutil.pixelGrid
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Motif
import com.jaygindin.graincraft.core.design.PixelPicture
import com.jaygindin.graincraft.core.design.fitMotif
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WIDE = 1400
private const val TALL = 900

private const val STAR = "picture-star_of_david"
private const val FINER = "$STAR-finer"
private const val WARNING = "$STAR-warning"
private const val FINER_REASON = "$STAR-finer-reason"

/** The Star of David card in the Pictures dialog, with its Finer switch. */
@OptIn(ExperimentalTestApi::class)
class StarCardTest {
  private val star = PixelPicture.STAR_OF_DAVID

  private fun picturesDialog(
    design: BoardDesign = PreviewExamples.g,
    block: ComposeUiTest.(LiveEditor) -> Unit,
  ) =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(design) { editor ->
        onNodeWithTag("grid-pictures").performScrollTo().performClick()
        awaitTag("pictures-dialog")
        block(editor)
      }
    }

  private fun withWidth(width: Length): BoardDesign {
    val g = PreviewExamples.g
    return g.copy(finished = g.finished.copy(width = width))
  }

  private fun ComposeUiTest.applyAndExpect(editor: LiveEditor, motif: Motif) {
    val state = editor.viewModel.state.value
    val expected = fitMotif(motif, state.design.finished, editor.viewModel.pixelGrid.palette)
    onNodeWithTag("pictures-apply").assertIsEnabled().performClick()
    waitForIdle()
    awaitUntil { editor.viewModel.pixelGrid == expected }
  }

  @Test
  fun finerSelectsTheStarWarnsOfThePiecesAndAppliesTheFinerStar() = picturesDialog { editor ->
    onNodeWithTag(WARNING, useUnmergedTree = true).assertDoesNotExist()
    onNodeWithTag(FINER).performScrollTo().performClick()
    onNodeWithTag(STAR).assertIsSelected()
    // On example G's 15" x 12" board the 29-row star takes 37 columns (5 x 29 <= 4 x 37), and 15"
    // in cells of 12/37" is 46.25: 46 rows leave an odd 21 beside the 25-wide star, so 47.
    // 37 x 47 = 1,739 pieces, about 1,700.
    onNodeWithTag(WARNING, useUnmergedTree = true).assertTextEquals("About 1,700 pieces to glue up")
    applyAndExpect(editor, star.finer!!)
  }

  @Test
  fun switchingFinerBackOffAppliesTheUsualStar() = picturesDialog { editor ->
    onNodeWithTag(FINER).performScrollTo().performClick()
    onNodeWithTag(FINER).performClick()
    onNodeWithTag(WARNING, useUnmergedTree = true).assertDoesNotExist()
    onNodeWithTag(STAR).assertIsSelected()
    applyAndExpect(editor, star.motif)
  }

  @Test
  fun onABoardTooNarrowForTheFinerStarItsSwitchIsDisabledWithTheReason() =
    // 7" holds 28 quarter-inch columns; the 29-row star needs 31.
    picturesDialog(withWidth(Length.inches(7))) { editor ->
      onNodeWithTag(FINER).performScrollTo().assertIsNotEnabled()
      onNodeWithTag(FINER_REASON, useUnmergedTree = true)
        .assertTextEquals("Too fine for this board: its cells would be under 1/4\"")
      onNodeWithTag(STAR).performClick()
      applyAndExpect(editor, star.motif)
    }

  @Test
  fun onABoardTooNarrowForTheStarItsCardIsDisabledWithTheReason() =
    // 5" holds 20 quarter-inch columns; the 21-row star needs 23. The other cards still work.
    picturesDialog(withWidth(Length.inches(5))) { editor ->
      onNodeWithTag(STAR).performScrollTo().assertIsNotEnabled()
      onNodeWithTag("$STAR-reason", useUnmergedTree = true)
        .assertTextEquals("Too fine for this board: its cells would be under 1/4\"")
      onNodeWithTag(FINER).assertDoesNotExist()
      onNodeWithTag("picture-heart").performClick()
      applyAndExpect(editor, PixelPicture.HEART.motif)
    }

  @Test
  fun withFinerOnEveryFieldAndButtonShowsAtTheScreenshotSize() =
    runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
      withEditor(PreviewExamples.g) {
        onNodeWithTag("grid-pictures").performScrollTo().performClick()
        awaitTag("pictures-dialog")
        onNodeWithTag(FINER).performClick()
        onNodeWithTag(WARNING, useUnmergedTree = true).assertIsDisplayed()
        listOf(
            "picture-initials-text",
            "picture-heart-first",
            "picture-heart-second",
            "pictures-cancel",
            "pictures-apply",
          )
          .forEach { onNodeWithTag(it).assertIsDisplayed() }
      }
    }

  @Test
  fun piecesAreRoundedToTheNearestHundredFromAThousandAndTenBelow() {
    assertEquals("About 1,800 pieces to glue up", piecesToGlueUp(1813))
    assertEquals("About 1,900 pieces to glue up", piecesToGlueUp(1850))
    assertEquals("About 950 pieces to glue up", piecesToGlueUp(945))
    assertEquals("About 1,000 pieces to glue up", piecesToGlueUp(995))
    assertEquals("About 12,300 pieces to glue up", piecesToGlueUp(12_345))
  }
}
