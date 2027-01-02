package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.stock.loseClaims
import com.gindin.graincraft.core.stock.markBuilt
import com.gindin.graincraft.core.stock.stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The end of a board in progress. Its maple was never in the list, which is no matter. */
@OptIn(ExperimentalTestApi::class)
class MarkBuiltDialogTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val longer =
    PreviewExamples.a.copy(
      finished =
        PreviewExamples.a.finished.copy(length = PreviewExamples.a.finished.length + inch(1)),
    )
  private val started = Rack(PlanLumber.w).started(PreviewExamples.a, "1")

  private fun marking(rack: Rack = started, check: ComposeUiTest.(PlannedBoard) -> Unit) {
    var n = 0
    val board = { PlannedBoard(a, storeOf(rack), newId = { "new-${++n}" }) }
    boardTab(emptyList(), board) {
      tap("board-menu")
      onNodeWithTag("board-mark-built").assertTextEquals("Mark as built")
      tap("board-mark-built")
      check(it)
    }
  }

  private fun PlannedBoard.build() = rackNow().builds.single()

  @Test
  fun eachPieceStillHeldIsSettledFirst() = marking { board ->
    onNodeWithText("Mark ${PreviewExamples.a.name} as built?").assertExists()
    onNodeWithTag("built-confirm").assertIsNotEnabled()
    for ((id, text) in listOf("wal9" to "WAL 9 · 1 strip", "wal14" to "WAL 14 · 3 strips")) {
      onNode(hasText(text) and hasAnyAncestor(hasTestTag("built-piece-$id"))).assertExists()
    }

    // The question waits while the cuts are recorded.
    tap("built-record-wal14")
    onNodeWithTag("built-confirm").assertDoesNotExist()
    onNodeWithText("Record cuts of WAL 14").assertExists()
    tap("cut-save")
    onNodeWithTag("built-piece-wal14").assertDoesNotExist()
    onNodeWithTag("built-confirm").assertIsNotEnabled()

    tap("built-release-wal9")
    onNodeWithTag("built-piece-wal9").assertDoesNotExist()
    assertEquals(LostReason.RELEASED, board.build().pieces.getValue("wal9").lost)
    onNodeWithTag("built-text")
      .assertTextEquals("It holds no lumber. You can start it again to make another.")
    onNodeWithTag("built-confirm").assertIsEnabled()
    assertNull(board.build().builtAtMillis)

    tap("built-confirm")
    assertEquals(42L, board.build().builtAtMillis)
    assertEquals(1, board.build().cuts.size)
    onNodeWithTag("built-confirm").assertDoesNotExist()
    // Another can be made, from what is left.
    onNodeWithTag("board-menu").assertDoesNotExist()
    onNodeWithTag("board-start").assertExists()
    onNodeWithTag("plan-piece-wal14").assertExists()
    assertEquals(3, board.rackNow().inRack().size)
  }

  @Test
  fun cancelLeavesTheBoardInProgress() = marking { board ->
    tap("built-cancel")
    onNodeWithTag("built-confirm").assertDoesNotExist()
    assertEquals(started, board.rackNow())
  }

  /** The board on the bench is what it is, whatever the design is by now. */
  @Test
  fun aBoardOfAnEarlierPlanCanBeBuilt() =
    marking(Rack(listOf(PlanLumber.wal14)).started(longer, "1")) { board ->
      onNodeWithTag("board-stale").assertExists()
      tap("built-record-wal14")
      tap("cut-save")
      onNodeWithTag("board-stale").assertExists()
      tap("built-confirm")
      assertEquals(42L, board.build().builtAtMillis)
    }

  @Test
  fun theDialogClosesWhenTheBoardIsStoppedElsewhere() = marking { board ->
    onNodeWithTag("built-confirm").assertExists()
    runOnIdle { board.rack.update { it.stop("1") } }
    waitForIdle()
    onNodeWithTag("built-confirm").assertDoesNotExist()
    assertNull(board.lumber.finishing.marking.value)
  }

  @Test
  fun theDialogClosesWhenTheBoardIsBuiltElsewhere() = marking { board ->
    onNodeWithTag("built-confirm").assertExists()
    runOnIdle {
      board.rack.update { rack ->
        listOf("wal9", "wal14")
          .fold(rack) { r, id -> r.loseClaims(id, LostReason.RELEASED) }
          .markBuilt("1", 7)
      }
    }
    waitForIdle()
    onNodeWithTag("built-confirm").assertDoesNotExist()
    assertNull(board.lumber.finishing.marking.value)
  }

  /** A hand edit took the piece out of the file, and the claim would hold the board up for ever. */
  @Test
  fun aPieceThatIsGoneCanOnlyBeReleased() =
    marking(started.copy(pieces = listOf(PlanLumber.wal9))) { board ->
      onNodeWithText("A piece no longer in the file · 3 strips").assertExists()
      onNodeWithTag("built-record-wal14").assertDoesNotExist()
      tap("built-release-wal14")
      assertEquals(setOf("wal9"), board.claimed())
    }

  @Test
  fun aBoardThatHoldsLumberIsNotBuiltAndABuiltOneNotTwice() = marking { board ->
    assertFalse(board.lumber.markBuilt())
    assertNull(board.build().builtAtMillis)
    board.rack.update { rack ->
      listOf("wal9", "wal14").fold(rack) { r, id -> r.loseClaims(id, LostReason.RELEASED) }
    }
    assertTrue(board.lumber.markBuilt())
    waitForIdle()
    assertFalse(board.lumber.markBuilt())
  }
}
