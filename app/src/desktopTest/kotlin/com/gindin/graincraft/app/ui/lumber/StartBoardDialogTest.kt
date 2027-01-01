package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.AppController
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.RackStore
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.claims
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class StartBoardDialogTest {
  private val size14 = """8/4 × 6-1/4" × 50" · top rack"""
  private val size9 = """1-3/4" × 1-3/4" × 24" · bin 2"""

  private fun ComposeUiTest.openStart() {
    onNodeWithTag("board-start").performClick()
    waitForIdle()
  }

  /** `WAL 20` is too short for a strip, and the oak is for another board. */
  @Test
  fun thePiecesThatFitAStripAreListedWithWhatTheyGive() =
    boardTab(PlanLumber.w + PlanLumber.wal20 + PlanLumber.oak1 + PlanLumber.map2) {
      onNodeWithTag("start-confirm").assertDoesNotExist()
      openStart()
      onNodeWithTag("start-piece-wal9").assertIsOn().assertTextEquals("WAL 9", size9, "1 strip")
      onNodeWithTag("start-piece-wal14").assertTextEquals("WAL 14", size14, "3 strips")
      onNodeWithTag("start-piece-map2").assertIsOn()
      onNodeWithTag("start-piece-wal20").assertDoesNotExist()
      onNodeWithTag("start-piece-oak1").assertDoesNotExist()
      onNodeWithTag("start-nothing").assertTextEquals("Nothing to buy.")
    }

  @Test
  fun untickingPlansAgainAndStartTakesWhatIsShown() =
    boardTab(PlanLumber.w) { board ->
      openStart()
      onNodeWithTag("start-hard-maple-8").assertExists()
      onNodeWithTag("start-piece-wal9").performClick().assertIsOff()
      onNodeWithTag("start-piece-wal9").assertTextEquals("WAL 9", size9)
      onNodeWithTag("start-piece-wal14").assertTextEquals("WAL 14", size14, "4 strips")

      onNodeWithTag("start-confirm").performClick()
      waitForIdle()
      onNodeWithTag("start-confirm").assertDoesNotExist()
      assertEquals(setOf("wal14"), board.claimed())
      onNodeWithTag("board-start").assertDoesNotExist()
      onNodeWithTag("board-menu").assertTextEquals("In progress")
    }

  @Test
  fun aPieceThePlanHasNoUseForIsNotNeeded() =
    boardTab(PlanLumber.w + PlanLumber.wal14.copy(id = "more", location = "")) {
      openStart()
      val texts =
        listOf("wal14", "more").map { id ->
          onNodeWithTag("start-piece-$id").fetchSemanticsNode().config.toString()
        }
      assertEquals(1, texts.count { "Not needed" in it }, "$texts")
    }

  @Test
  fun leavingTheDialogClaimsNothing() =
    boardTab(PlanLumber.w) { board ->
      openStart()
      onNodeWithTag("start-piece-wal9").performClick()
      onNodeWithTag("start-cancel").performClick()
      waitForIdle()
      assertEquals(emptySet(), board.claimed())
      // What was left out the last time isn't now.
      openStart()
      onNodeWithTag("start-piece-wal9").assertIsOn()
    }

  @Test
  fun aBoardCanStartWithAllItsLumberToBuy() =
    boardTab(emptyList()) { board ->
      openStart()
      onNodeWithText("None of your lumber fits this board.").assertExists()
      onNodeWithTag("start-confirm").performClick()
      waitForIdle()
      assertNotNull(board.ready().build)
      onNodeWithTag("board-menu").assertExists()
      onNodeWithText("From your lumber").assertDoesNotExist()
      onNodeWithTag("lumber-hard-maple-8").assertExists()
    }

  /** As when a sync brings another board that took it, just before the press. */
  @Test
  fun aPieceTakenMeanwhileIsNotClaimed() {
    val time = TestCoroutineScheduler()
    val a = PreviewExamples.compile(PreviewExamples.a)
    val compute = StandardTestDispatcher(time)
    boardTab(
      PlanLumber.w,
      { PlannedBoard(a, storeWith(PlanLumber.w), compute) },
      planning = time::runCurrent,
    ) { board ->
      onNodeWithTag("board-start").performClick()
      time.runCurrent()
      waitForIdle()
      runOnIdle { board.rack.update { it.started(walnutEndGrain, "1") } }

      onNodeWithTag("start-confirm").assertIsEnabled().performClick()
      assertEquals(listOf("1"), board.rackNow().builds.map { it.id })

      time.runCurrent()
      waitForIdle()
      onNodeWithText("None of your lumber fits this board.").assertExists()
      onNodeWithTag("start-confirm").assertIsEnabled()
    }
  }

  @Test
  fun aLockedRackHasNoStart() {
    for (locked in listOf(RackLoad.Newer, RackLoad.Unreadable("rack.json"))) {
      val a = PreviewExamples.compile(PreviewExamples.a)
      runDesktopComposeUiTest(1600, 1200) {
        val board = PlannedBoard(a, FakeWorkspaceStore(rack = locked))
        awaitUntil { board.rack.load.value != null }
        setContent { LumberTabHost(a, board.lumber.state.value, board = board.lumber) }
        waitForIdle()
        onNodeWithTag("board-start").assertDoesNotExist()
        onNodeWithText("Shopping list").assertExists()
      }
    }
  }

  @Test
  fun startWaitsForThePlanAndSaysWhatIsTried() {
    val search = HeldSearch()
    val a = PreviewExamples.compile(PreviewExamples.a)
    boardTab(
      PlanLumber.w,
      { PlannedBoard(a, storeWith(PlanLumber.w), planner = search.planner) },
    ) {
      openStart()
      onNodeWithTag("start-confirm").assertIsNotEnabled()
      // The tab's own search is at the first piece by now, and the dialog shares it.
      search.goOn()
      awaitUntil {
        onAllNodesWithTagCount("start-checking") == 1
      }
      onNodeWithTag("start-checking").assertTextEquals("Checking WAL 14")
      onNodeWithTag("start-total").assertDoesNotExist()
      search.goOn()
      awaitUntil { onAllNodesWithTagCount("start-total") == 1 }
      onNodeWithTag("start-confirm").assertIsEnabled()
    }
  }

  private fun ComposeUiTest.onAllNodesWithTagCount(tag: String) =
    onAllNodesWithTag(tag).fetchSemanticsNodes().size
}

/** The dialog's plan, in virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class StartBoardTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private fun opened(each: Long): SearchedBoard {
    val long = SearchedBoard(each = 1)
    long.after(5_000)
    long.each = each
    long.board.lumber.starting.open()
    long.after(5_000)
    return long
  }

  private val SearchedBoard.starting
    get() = board.lumber.starting

  @Test
  fun eachTickForgetsTheSearchBefore() {
    val long = opened(each = 450)
    long.tried.clear()
    long.starting.use("wal9", false)
    long.after(500)
    assertEquals(listOf("MAP 1", "MAP 2"), long.tried)

    long.starting.use("map1", false)
    assertFalse(long.board.lumber.start(setOf("wal9", "map1")), "not planned yet")
    assertFalse(long.board.lumber.start(setOf("wal9")), "not what is ticked")
    long.tried.clear()
    long.after(5_000)
    assertEquals(listOf("MAP 2", "WAL 14"), long.tried)
    assertTrue(long.board.lumber.start(setOf("wal9", "map1")))
    assertEquals(setOf("map2", "wal14"), long.board.claimed())
  }

  /** The last plan stays as long as the tab's does, so that the dialog doesn't jump. */
  @Test
  fun thePlanBeforeStaysForAThirdOfASecondButCantBeStarted() {
    val long = opened(each = 450)
    long.starting.use("wal9", false)
    long.after(332)
    val kept = assertNotNull(long.starting.shown.value)
    assertNotNull(kept.plan)
    assertFalse(kept.finished)
    assertFalse(long.board.lumber.start(setOf("wal9")))
    long.after(1)
    assertNull(assertNotNull(long.starting.shown.value).plan)
  }

  /** The plan that is still shown is for the piece that was just unticked too. */
  @Test
  fun aTickNotYetHeardOfCantBeStarted() {
    val time = TestCoroutineScheduler()
    val a = PreviewExamples.compile(PreviewExamples.a)
    val board = PlannedBoard(a, storeWith(PlanLumber.w), StandardTestDispatcher(time))
    board.lumber.starting.open()
    time.advanceUntilIdle()
    board.lumber.starting.use("wal9", false)
    assertTrue(assertNotNull(board.lumber.starting.shown.value).finished)
    assertFalse(board.lumber.start(setOf("wal9")))
    time.advanceUntilIdle()
    assertTrue(board.lumber.start(setOf("wal9")))
    assertEquals(setOf("wal14"), board.claimed())
    // Closed at once, not only when it hears that the board is in progress.
    assertNull(board.lumber.starting.without.value)
  }

  @Test
  fun aSecondPressStartsNoSecondBoard() {
    val long = opened(each = 1)
    assertTrue(long.board.lumber.start(emptySet()))
    assertFalse(long.board.lumber.start(emptySet()))
    assertEquals(1, long.board.rackNow().builds.size)
  }

  /** The window is closed right after Start, while the change before is still being written. */
  @Test
  fun aStartIsSavedBeforeTheWindowCloses() = runTest {
    val inner = storeWith(PlanLumber.w)
    val store =
      object : RackStore by inner {
        override suspend fun saveRack(rack: Rack, basedOn: Rack?): Rack {
          delay(100)
          return inner.saveRack(rack, basedOn)
        }
      }
    val board = PlannedBoard(PreviewExamples.compile(PreviewExamples.a), store)
    val controller = AppController()
    controller.finishBeforeClosing(board.rack::flush)
    board.rack.update { it.keepAnyway("wal9", true) }
    board.startWithout()

    controller.prepareToClose(null)

    assertEquals(setOf("wal9", "wal14"), inner.savedRacks.last().claims().keys)
  }

  @Test
  fun aBoardStartedElsewhereClosesTheDialog() {
    val long = opened(each = 1)
    long.board.rack.update { it.started(PreviewExamples.a, "1") }
    long.after(5_000)
    assertNull(long.starting.without.value)
    long.board.lumber.stop()
    long.after(5_000)
    assertNull(long.starting.without.value)
  }

  @Test
  fun aDesignThatCantBeBuiltClosesTheDialog() {
    val long = opened(each = 1)
    long.board.compiled.tryEmit(null)
    long.after(5_000)
    assertNull(long.starting.without.value)
    assertFalse(long.board.lumber.start(emptySet()))
  }
}
