package com.gindin.graincraft.app.viewer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test

/** The phone's Lumber tab over a rack the board can come from. */
@OptIn(ExperimentalTestApi::class)
class BoardLumberTabTest {
  @Test
  fun theLumberTabPlansFromTheRack() =
    board(PreviewExamples.a, pieces = PlanLumber.w) {
      open("lumber")
      onNodeWithTag("plan-piece-wal9").assertTextEquals("WAL 9", "1 strip")
      onNodeWithTag("lumber-hard-maple-8").performScrollTo().assertIsDisplayed()
      onNodeWithTag("lumber-black-walnut-8").assertDoesNotExist()
      onNodeWithTag("plan-piece-wal14").performScrollTo().performClick()
      onNodeWithText("Rip 3 strips 1-1/2\" wide: E, F and G.").performScrollTo().assertIsDisplayed()
    }

  @Test
  fun anOpenPieceOutlastsAVisitToThePreview() =
    board(PreviewExamples.a, pieces = PlanLumber.w) {
      open("lumber")
      onNodeWithTag("plan-piece-wal14").performClick()
      open("preview")
      onNodeWithTag("plan-cuts-wal14").assertDoesNotExist()
      open("lumber")
      onNodeWithTag("plan-cuts-wal14").assertExists()
    }

  @Test
  fun anOpenPieceSaysWhatBoardItIsAndWhere() =
    board(PreviewExamples.a, pieces = PlanLumber.w) {
      open("lumber")
      onNodeWithTag("plan-piece-wal14").performClick()
      onNodeWithText("Size: 8/4 × 6-1/4\" × 50\" rough").assertExists()
      onNodeWithText("Where: top rack").assertExists()
    }

  @Test
  fun theWholeOfALongPieceShows() =
    board(PreviewExamples.a, pieces = PlanLumber.w) {
      open("lumber")
      onNodeWithTag("plan-piece-wal14").performClick()
      onNodeWithTag("diagram-canvas").assertExists()
      onNodeWithTag("diagram-scrollbar").assertDoesNotExist()
    }

  @Test
  fun theBuildTabNamesThePieces() =
    board(PreviewExamples.a, pieces = PlanLumber.w) {
      open("build")
      onNodeWithText(
          """Cut strips E, F and G from WAL 14, by its steps under "From your lumber".""",
        )
        .assertExists()
      onNodeWithText("""Cut strip A from WAL 9, by its steps under "From your lumber".""")
        .assertExists()
    }
}
