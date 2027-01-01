package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.loseClaims
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

private val a = PreviewExamples.compile(PreviewExamples.a)

/** A board in progress that misses maple, while it is looked for in the rack. */
@OptIn(ExperimentalTestApi::class)
class StillLookingTest {
  private fun looking(free: StockPiece, check: ComposeUiTest.(PlannedBoard, HeldSearch) -> Unit) {
    val search = HeldSearch()
    val rack = Rack(PlanLumber.w).started(PreviewExamples.a, "1")
    val store = storeOf(rack.copy(pieces = rack.pieces + free))
    boardTab(emptyList(), { PlannedBoard(a, store, planner = search.planner) }) { board ->
      onNodeWithTag("plan-piece-wal14").assertTextEquals("WAL 14", "3 strips")
      assertNothingIsConcluded()
      awaitTag("lumber-checking")
      onNodeWithTag("lumber-checking").assertTextEquals("Checking ${free.label}")
      onNodeWithTag("plan-piece-wal14").assertExists()
      assertNothingIsConcluded()
      check(board, search)
    }
  }

  private fun ComposeUiTest.assertNothingIsConcluded() {
    onNodeWithTag("lumber-not-planned").assertDoesNotExist()
    onNodeWithText("Shopping list").assertDoesNotExist()
  }

  @Test
  fun whatIsFoundIsOffered() =
    looking(PlanLumber.map2) { board, search ->
      search.goOn()
      awaitTag("board-offer-map2")
      onNodeWithTag("lumber-checking").assertDoesNotExist()
      onNodeWithText("Shopping list").assertExists()
      assertNotNull(board.ready().offer)
    }

  @Test
  fun onlyThenIsItSaidThatNothingIsFound() =
    looking(PlanLumber.map1) { board, search ->
      search.goOn()
      awaitTag("lumber-not-planned")
      onNodeWithTag("lumber-not-planned")
        .assertTextEquals("Not planned from your lumber: 4 Hard Maple strips.")
      onNodeWithText("Shopping list").assertExists()
      assertNull(board.ready().offer)
    }
}

/** An offer while the rack changes, in virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class OfferKeptTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  /** Example A's board, which was started without the `MAP 2` that it is offered. */
  private fun offered(): SearchedBoard {
    val long = SearchedBoard(each = 1)
    long.after(5_000)
    long.board.lumber.starting.open()
    long.board.lumber.starting.use("map2", false)
    long.after(5_000)
    long.board.lumber.start(setOf("map2"))
    long.after(5_000)
    assertEquals(listOf("map2"), long.offer())
    long.each = 450
    return long
  }

  private fun SearchedBoard.offer() = board.ready().offer?.pieces?.map { it.piece.id }

  @Test
  fun anOfferStaysForAThirdOfASecondWhileTheRackChanges() {
    val long = offered()
    val more = PlanLumber.wal14.copy(id = "more")
    long.board.rack.update { it.copy(pieces = it.pieces + more) }
    long.after(332)
    assertEquals(listOf("map2"), long.offer())
    long.after(1)
    assertNull(long.offer())
    long.after(5_000)
    assertEquals(listOf("map2"), long.offer())
  }

  @Test
  fun anOfferForOtherStripsDoesNotStay() {
    val long = offered()
    long.board.rack.update { it.loseClaims("wal9", LostReason.RELEASED) }
    long.after(0)
    assertNull(long.offer())
    long.after(5_000)
    assertEquals(setOf("map2", "wal9"), long.offer()?.toSet())
  }
}
