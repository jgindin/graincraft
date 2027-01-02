package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.loseClaims
import com.gindin.graincraft.core.stock.recordCuts
import com.gindin.graincraft.core.sync.RackSide
import com.gindin.graincraft.core.sync.combineRacks
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

private val a = PreviewExamples.compile(PreviewExamples.a)

/** What is told of the pieces a board no longer holds. */
@OptIn(ExperimentalCoroutinesApi::class)
class LostClaimTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private fun PlannedBoard.lostTexts() = ready().lost.map(::lostText)

  @Test
  fun aLostClaimSaysWhy() {
    val rack = Rack(PlanLumber.w).started(PreviewExamples.a, "1")
    fun lost(reason: LostReason) = PlannedBoard(a, storeOf(rack.loseClaims("wal14", reason)))
    assertEquals(emptyList(), lost(LostReason.RELEASED).lostTexts())
    assertEquals(
      listOf("WAL 14 has changed, and its strips no longer fit."),
      lost(LostReason.CHANGED).lostTexts(),
    )
    assertEquals(
      listOf("WAL 14 went to another board, which was started first."),
      lost(LostReason.CLAIMED_ELSEWHERE).lostTexts(),
    )
  }

  @Test
  fun aPieceTakenByAnotherBoardSaysWhich() {
    val rack =
      Rack(PlanLumber.w)
        .started(PreviewExamples.a, "1")
        .loseClaims("wal14", LostReason.CLAIMED_ELSEWHERE)
        .started(walnutEndGrain.copy(name = "Cherry checkerboard"), "2", at = 4)
    val board = PlannedBoard(a, storeOf(rack))
    val text = "WAL 14 went to Cherry checkerboard, which was started first."
    assertEquals(listOf(text), board.lostTexts())

    // It still went there once that board has cut it and holds it no more.
    val whole = RecordedCuts(marked = null)
    board.rack.update { it.recordCuts("2", "wal14", whole, board.rack::newId, 60) }
    assertEquals(setOf("wal9"), board.claimed())
    assertEquals(listOf(text), board.lostTexts())
  }

  /** Another board was cut from it once, before this one claimed what was left. */
  @Test
  fun aBoardThatCutThePieceBeforeIsNotBlamed() {
    val whole = RecordedCuts(PlanLumber.wal14.size)
    val before =
      Rack(PlanLumber.w)
        .started(walnutEndGrain, "0", at = 1)
        .recordCuts("0", "wal14", whole, { "cut" }, 20)
        .stopClaims()
    val rack = before.started(PreviewExamples.a, "1")
    val lost = rack.loseClaims("wal14", LostReason.CLAIMED_ELSEWHERE)
    assertEquals(
      listOf("WAL 14 went to another board, which was started first."),
      PlannedBoard(a, storeOf(lost)).lostTexts(),
    )
  }

  @Test
  fun neitherOfTwoBoardsThatCutThePieceSinceIsNamed() {
    val rack =
      Rack(PlanLumber.w)
        .started(PreviewExamples.a, "1")
        .loseClaims("wal14", LostReason.CLAIMED_ELSEWHERE)
        .cutFor("2")
    assertTrue("Walnut end grain" in PlannedBoard(a, storeOf(rack)).lostTexts().single())
    assertTrue("another board" in PlannedBoard(a, storeOf(rack.cutFor("3"))).lostTexts().single())
  }

  /** A board of its own takes `WAL 14`, cuts nothing off it and gives it back. */
  private fun Rack.cutFor(id: String) =
    started(walnutEndGrain.copy(id = id), id)
      .recordCuts(id, "wal14", RecordedCuts(PlanLumber.wal14.size), { "cut $id" }, 20)

  private fun Rack.stopClaims() = loseClaims("wal9", LostReason.RELEASED)

  /** The record knows only that the piece was cut or used up since; who did it says more. */
  @Test
  fun aPieceCutForABoardStartedFirstWentThere() {
    val base = Rack(PlanLumber.w)
    val later = base.started(PreviewExamples.a, "2", at = 6)
    fun told(by: Rack, marked: PieceSize?): String {
      val cut = by.recordCuts("1", "wal14", RecordedCuts(marked), { "cut" }, 20)
      val both = combineRacks(base, RackSide(cut, 1), RackSide(later, 2)).rack
      return PlannedBoard(a, storeOf(both)).lostTexts().single { "WAL 14" in it }
    }
    val earlier = base.started(walnutEndGrain, "1", at = 5)
    val went = "WAL 14 went to Walnut end grain, which was started first."
    assertEquals(went, told(earlier, PlanLumber.wal14.size))
    assertEquals(went, told(earlier, null))
    val last = base.started(walnutEndGrain, "1", at = 7)
    assertEquals(
      "WAL 14 has changed, and its strips no longer fit.",
      told(last, PlanLumber.wal14.size),
    )
    assertEquals("WAL 14 is no longer in your lumber.", told(last, null))
  }

  /** And not once it is back, or once its strips come from something else. */
  @Test
  fun aRemovedPieceIsMissedWhileItsStripsAre() {
    val board = PlannedBoard(a)
    board.startWithout()
    board.rack.update {
      it.loseClaims("wal9", LostReason.REMOVED).remove("wal9", RemovalReason.USED, "", 50)
    }
    assertEquals(listOf("WAL 9 is no longer in your lumber."), board.lostTexts())

    board.rack.update { it.restore("wal9") }
    assertEquals(emptyList(), board.lostTexts())

    board.rack.update { it.remove("wal9", RemovalReason.USED, "", 50) }
    val more = PlanLumber.wal14.copy(id = "more")
    board.rack.update { it.copy(pieces = it.pieces + more) }
    board.lumber.claimOffer()
    assertEquals(emptyList(), board.lostTexts())
  }
}
