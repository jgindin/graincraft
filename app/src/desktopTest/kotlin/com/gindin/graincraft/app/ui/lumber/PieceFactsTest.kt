package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test
import kotlin.test.assertTrue

/** An open piece says which board to fetch. */
@OptIn(ExperimentalTestApi::class)
class PieceFactsTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)

  /** Above its drawing, and its place only there. */
  @Test
  fun anOpenPieceSaysWhatBoardItIsAndWhere() =
    lumberTab(a, PlanLumber.w) {
      onNodeWithTag("plan-piece-wal14").assertTextEquals("WAL 14", "3 strips")
      onNodeWithText("top rack", substring = true).assertDoesNotExist()
      onNodeWithTag("plan-piece-wal14").performClick()
      fun top(text: String) = onNodeWithText(text).fetchSemanticsNode().positionInRoot.y
      val size = top("""Size: 8/4 × 6-1/4" × 50" rough""")
      val where = top("Where: top rack")
      val drawing = onNodeWithTag("diagram-canvas").fetchSemanticsNode().positionInRoot.y
      assertTrue(size < where && where < drawing, "$size, $where and $drawing")
      onNodeWithText("Details").assertDoesNotExist()
    }

  @Test
  fun aPieceWithoutAPlaceSaysOnlyItsSize() =
    lumberTab(a, listOf(PlanLumber.wal14, PlanLumber.wal9.copy(location = ""))) {
      onNodeWithTag("plan-piece-wal9").performClick()
      onNodeWithText("""Size: 1-3/4" × 1-3/4" × 24" surfaced""").assertExists()
      onNodeWithText("Where:", substring = true).assertDoesNotExist()
    }
}
