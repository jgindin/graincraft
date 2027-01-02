package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.loseClaims
import com.gindin.graincraft.core.stock.recordCuts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the Lumber tab says of a board in progress, and does with it. */
@OptIn(ExperimentalTestApi::class)
class BoardActionsTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val inProgress = Rack(PlanLumber.w).started(PreviewExamples.a, "1")

  private fun boardTab(rack: Rack, check: ComposeUiTest.(PlannedBoard) -> Unit) =
    boardTab(emptyList(), { PlannedBoard(a, storeOf(rack)) }, check = check)

  @Test
  fun aBoardInProgressShowsItsPiecesAndHasAMenu() =
    boardTab(inProgress) {
      onNodeWithTag("board-start").assertDoesNotExist()
      onNodeWithText("From your lumber").assertExists()
      onNodeWithTag("plan-piece-wal14").assertTextEquals("WAL 14", "3 strips")
      onNodeWithTag("lumber-hard-maple-8").assertExists()
      tap("board-menu")
      onNodeWithTag("board-plan-again").assertTextEquals("Plan again")
      onNodeWithTag("board-stop").assertTextEquals("Stop")
    }

  @Test
  fun aBuiltBoardCanBeStartedAgain() {
    val built = inProgress.builds.single().copy(pieces = emptyMap(), builtAtMillis = 9)
    boardTab(inProgress.copy(builds = listOf(built))) { board ->
      onNodeWithTag("board-menu").assertDoesNotExist()
      tap("board-start")
      tap("start-confirm")
      assertEquals(listOf(9L, null), board.rackNow().builds.map { it.builtAtMillis })
      onNodeWithTag("board-menu").assertExists()
    }
  }

  @Test
  fun thePiecesOfAnEarlierPlanCantBeOpened() =
    boardTab(inProgress) { board ->
      onNodeWithTag("plan-piece-wal14").assertHasClickAction()
      tap("plan-piece-wal14")
      onNodeWithTag("plan-cuts-wal14").assertExists()

      runOnIdle { board.profile.value = ShopProfile(kerf = inch(0, 7, 8)) }
      waitForIdle()
      onNodeWithTag("board-stale")
        .assertTextEquals("This lumber plan is for an earlier version of the board.")
      onNodeWithTag("plan-cuts-wal14").assertDoesNotExist()
      onNodeWithTag("plan-piece-wal14").assertIsNotEnabled()
      onNodeWithText("Shopping list").assertDoesNotExist()

      tap("board-stale-plan-again")
      onNodeWithTag("board-stale").assertDoesNotExist()
      onNodeWithText("Shopping list").assertExists()
      assertTrue(board.ready().build != null)
    }

  /** What it misses is to be worked out again first. */
  @Test
  fun anEarlierPlanIsOfferedNothing() =
    boardTab(inProgress.copy(pieces = inProgress.pieces + PlanLumber.map2)) { board ->
      onNodeWithTag("board-offer-map2").assertExists()
      runOnIdle { board.profile.value = ShopProfile(kerf = inch(0, 7, 8)) }
      waitForIdle()
      onNodeWithTag("board-stale").assertExists()
      onNodeWithTag("board-offer-map2").assertDoesNotExist()
    }

  @Test
  fun planAgainIsInTheMenuToo() =
    boardTab(inProgress) { board ->
      // One walnut piece is released on the Lumber screen, and so can be planned again.
      runOnIdle { board.rack.update { it.loseClaims("wal9", LostReason.RELEASED) } }
      assertEquals(setOf("wal14"), board.claimed())
      tap("board-menu")
      tap("board-plan-again")
      assertEquals(setOf("wal9", "wal14"), board.claimed())
    }

  @Test
  fun anOfferIsTakenWithOnePress() =
    boardTab(inProgress.copy(pieces = inProgress.pieces + PlanLumber.map2)) { board ->
      onNodeWithTag("board-offer-map2").assertTextEquals("MAP 2 can give 4 strips.")
      // They are on offer, so it is not said that nothing could be planned for them.
      onNodeWithTag("lumber-not-planned").assertDoesNotExist()
      onNodeWithTag("lumber-hard-maple-8").assertDoesNotExist()
      onNodeWithTag("lumber-nothing").assertExists()
      onNodeWithTag("board-offer-use").assertTextEquals("Use it")
      tap("board-offer-use")
      onNodeWithTag("board-offer-map2").assertDoesNotExist()
      onNodeWithTag("plan-piece-map2").assertTextEquals("MAP 2", "4 strips")
      onNodeWithTag("lumber-nothing").assertExists()
      assertEquals(setOf("wal9", "wal14", "map2"), board.claimed())
    }

  @Test
  fun anOfferOfSeveralPiecesIsTakenTogether() {
    val narrow = PlanLumber.map2.size.copy(width = inch(3, 3, 4), length = inch(24))
    val maple = listOf("m1", "m2").map { PlanLumber.map2.copy(id = it, size = narrow) }
    boardTab(inProgress.copy(pieces = inProgress.pieces + maple)) { board ->
      onNodeWithTag("board-offer-m1").assertTextEquals("MAP 2 can give 2 strips.")
      onNodeWithTag("board-offer-m2").assertExists()
      onNodeWithTag("board-offer-use").assertTextEquals("Use them")
      tap("board-offer-use")
      assertEquals(setOf("wal9", "wal14", "m1", "m2"), board.claimed())
    }
  }

  @Test
  fun aPieceInUseIsNamedWithItsBoard() =
    boardTab(Rack(PlanLumber.w).started(walnutEndGrain, "1")) {
      onNodeWithTag("board-in-use-wal14").assertTextEquals("WAL 14 is in use for Walnut end grain.")
      onNodeWithText("From your lumber").assertDoesNotExist()
      onNodeWithTag("board-start").assertExists()
    }

  @Test
  fun aLostPieceSaysWhy() =
    boardTab(inProgress.loseClaims("wal14", LostReason.CHANGED)) {
      onNodeWithTag("board-lost-wal14")
        .assertTextEquals("WAL 14 has changed, and its strips no longer fit.")
    }
}

/** Stopping a board from the Lumber tab. */
@OptIn(ExperimentalTestApi::class)
class StopBoardTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val inProgress = Rack(PlanLumber.w).started(PreviewExamples.a, "1")

  private fun boardTab(rack: Rack, check: ComposeUiTest.(PlannedBoard) -> Unit) =
    boardTab(emptyList(), { PlannedBoard(a, storeOf(rack)) }, check = check)

  @Test
  fun stopAsksFirst() =
    boardTab(inProgress) { board ->
      tap("board-menu")
      tap("board-stop")
      onNodeWithText("Its lumber is released. Pieces already cut stay cut.").assertExists()
      tap("board-stop-cancel")
      assertEquals(setOf("wal9", "wal14"), board.claimed())

      tap("board-menu")
      tap("board-stop")
      tap("board-stop-confirm")
      assertEquals(emptySet(), board.claimed())
      onNodeWithTag("board-start").assertExists()
    }

  /** The next start plans every strip afresh, also those that are on the bench. */
  @Test
  fun stopSaysThatStripsAlreadyCutWontCount() {
    val cut = inProgress.recordCuts("1", "wal14", RecordedCuts(null), { "cut" }, 20)
    boardTab(cut) { _ ->
      tap("board-menu")
      tap("board-stop")
      onNodeWithText(
          "Its lumber is released. Pieces already cut stay cut. Strips already cut won't be " +
            "counted if you start it again.",
        )
        .assertExists()
    }
  }
}
