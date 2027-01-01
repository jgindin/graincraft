package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.gindin.graincraft.app.AppAction
import com.gindin.graincraft.app.AppController
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.editor.openInApp
import com.gindin.graincraft.app.ui.editor.withEditor
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.viewer.FakePrinter
import com.gindin.graincraft.app.viewer.PHONE
import com.gindin.graincraft.app.viewer.open
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.app.viewer.viewer
import com.gindin.graincraft.core.stock.Rack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the screens say while a board is being planned, and that the whole app plans it once. */
@OptIn(ExperimentalTestApi::class)
class CheckingOnScreenTest {
  private fun ComposeUiTest.awaitChecking(name: String) {
    awaitUntil { onAllNodesWithText("Checking $name").fetchSemanticsNodes().isNotEmpty() }
    onNodeWithTag("lumber-checking").assertTextEquals("Checking $name")
  }

  @Test
  fun theLumberTabNamesEachPieceAndThenShowsThePlan() {
    val search = HeldSearch()
    runDesktopComposeUiTest(1400, 900) {
      withEditor(PreviewExamples.a, pieces = PlanLumber.w, planner = search.planner) {
        onNodeWithTag("tab-lumber").performClick()
        awaitChecking("WAL 9")
        onNodeWithText("From your lumber").assertDoesNotExist()
        search.goOn()
        awaitChecking("WAL 14")
        search.goOn()
        awaitTag("plan-piece-wal9")
        onNodeWithTag("lumber-checking").assertDoesNotExist()
      }
    }
  }

  /** The guide can be read meanwhile, but it says that it may yet name pieces. */
  @Test
  fun theBuildTabNamesNoPiecesUntilThePlanIsThere() {
    val search = HeldSearch()
    runDesktopComposeUiTest(1400, 900) {
      withEditor(PreviewExamples.a, pieces = PlanLumber.w, planner = search.planner) {
        awaitChecking("WAL 9")
        onNodeWithTag("stage-1").assertExists()
        val named = { onAllNodesWithText("from WAL", substring = true).fetchSemanticsNodes().size }
        assertEquals(0, named())
        search.goOn(2)
        awaitUntil { named() > 0 }
        onNodeWithTag("lumber-checking").assertDoesNotExist()
      }
    }
  }

  private fun platform(search: HeldSearch) =
    FakePlatform(planner = search.planner).apply {
      store.rack = RackLoad.Ready(Rack(PlanLumber.w))
      store.designs["a"] = PreviewExamples.a.copy(id = "a")
    }

  /** The library begins the search, the open board goes on with it, and the packet needs none. */
  @Test
  fun theDesktopAppSearchesForABoardOnce() {
    val search = HeldSearch(unused = "wal9")
    val platform = platform(search)
    runDesktopComposeUiTest(1400, 900) {
      openInApp(platform)
      onNodeWithTag("tab-lumber").performClick()
      search.goOn()
      awaitChecking("WAL 14")
      search.goOn()
      awaitTag("plan-piece-wal14")
      onNodeWithTag("plan-piece-wal9").assertDoesNotExist()
      onNodeWithTag("editor-export").performClick()
      awaitUntil { platform.dialogs.saves.isNotEmpty() }
      assertIsThatPlan(platform.dialogs.saves.single().contents)
      assertEquals(1, search.searches)
    }
  }

  @Test
  fun theAndroidAppSaysTheSameAndSearchesOnce() {
    val search = HeldSearch(unused = "wal9")
    val printer = FakePrinter()
    viewer(PHONE, platform(search), printer) {
      awaitUntil { search.searches == 1 }
      tap("design-card-a")
      open("lumber")
      search.goOn()
      awaitChecking("WAL 14")
      search.goOn()
      awaitTag("plan-piece-wal14")
      onNodeWithTag("plan-piece-wal9").assertDoesNotExist()
      tap("board-print")
      awaitUntil { printer.jobs.isNotEmpty() }
      assertIsThatPlan(printer.jobs.single().second)
      assertEquals(1, search.searches)
    }
  }

  private fun assertIsThatPlan(packet: String) {
    assertTrue("WAL 14" in packet)
    assertFalse("WAL 9" in packet)
  }

  /** While the packet waits, its button says so, and pressing it again or Ctrl+P starts nothing. */
  @Test
  fun exportPacketShowsThatItWaitsForThePlan() {
    val search = HeldSearch()
    val platform = platform(search)
    val controller = AppController()
    runDesktopComposeUiTest(1400, 900) {
      openInApp(platform, controller)
      onNodeWithTag("editor-export-waiting", useUnmergedTree = true).assertDoesNotExist()
      onNodeWithTag("editor-export").assertIsEnabled().performClick()
      awaitWaiting("editor-export")
      onNodeWithTag("editor-export").assertTextEquals("Export packet").performClick()
      runOnIdle { assertTrue(controller.perform(AppAction.EXPORT_PACKET)) }
      waitForIdle()
      assertEquals(0, platform.dialogs.saves.size)

      search.goOn(2)
      awaitUntil { platform.dialogs.saves.isNotEmpty() }
      waitForIdle()
      assertEquals(1, platform.dialogs.saves.size)
      onNodeWithTag("editor-export").assertIsEnabled()
      onNodeWithTag("editor-export-waiting", useUnmergedTree = true).assertDoesNotExist()
    }
  }

  /** The print screen stays up in this test, and there is nothing to wait for while it does. */
  @Test
  fun printShowsThatItWaitsForThePlan() {
    val search = HeldSearch()
    val printer = FakePrinter()
    viewer(PHONE, platform(search), printer) {
      awaitUntil { search.searches == 1 }
      tap("design-card-a")
      tap("board-print")
      awaitWaiting("board-print")
      onNodeWithTag("board-print").assertContentDescriptionEquals("Print").performClick()
      waitForIdle()
      assertEquals(0, printer.jobs.size)

      search.goOn(2)
      awaitUntil { printer.jobs.isNotEmpty() }
      waitForIdle()
      assertEquals(1, printer.jobs.size)
      onNodeWithTag("board-print").assertIsEnabled()
      onNodeWithTag("board-print-waiting", useUnmergedTree = true).assertDoesNotExist()
    }
  }

  private fun ComposeUiTest.awaitWaiting(button: String) {
    awaitUntil {
      onAllNodesWithTag("$button-waiting", useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isNotEmpty()
    }
    onNodeWithTag(button).assertIsNotEnabled()
  }
}
