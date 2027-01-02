package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.IntSize
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.enterText
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.editor.openInApp
import com.gindin.graincraft.app.viewer.platformWithBoards
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.app.viewer.viewer
import com.gindin.graincraft.core.stock.Rack
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Lumber screen's details of a planned piece, opened over the design that plans on it. */
@OptIn(ExperimentalTestApi::class)
class PlannedPieceDetailsTest {
  /** WAL 14 opened in the Lumber tab of both apps, and its details over it. */
  private fun inBothApps(check: ComposeUiTest.(FakePlatform) -> Unit) {
    val desktop = FakePlatform(storeWith(PlanLumber.w))
    runDesktopComposeUiTest(1400, 900) {
      openInApp(desktop)
      openDetails()
      check(desktop)
    }
    val viewer = platformWithBoards()
    viewer.store.rack = RackLoad.Ready(Rack(PlanLumber.w))
    viewer(IntSize(411, 891), viewer) {
      tap("design-card-walnut")
      openDetails()
      check(viewer)
    }
  }

  private fun ComposeUiTest.openDetails() {
    tap("tab-lumber")
    awaitTag("plan-piece-wal14")
    tap("plan-piece-wal14")
    onNodeWithTag("plan-details-wal14").performScrollTo()
    tap("plan-details-wal14")
  }

  private fun ComposeUiTest.assertBackAtThePiece() {
    onNodeWithTag("piece-details").assertDoesNotExist()
    onNodeWithTag("plan-cuts-wal14").assertExists()
  }

  @Test
  fun aPiecesDetailsOpenOverTheDesignAndCloseBackToIt() = inBothApps {
    onNodeWithText("WAL 14 · Black Walnut").assertExists()
    onNodeWithText("Size: 8/4 × 6-1/4\" × 50\", rough").assertExists()
    onNodeWithText("Where: top rack").assertExists()
    onNodeWithTag("plan-cuts-wal14").assertExists()
    tap("piece-close")
    assertBackAtThePiece()
  }

  @Test
  fun editingThePieceReturnsToItAsItIsNow() = inBothApps {
    tap("piece-edit")
    onNodeWithTag("piece-details").assertDoesNotExist()
    onNodeWithTag("piece-location").performScrollTo().performTextReplacement("bin 7")
    tap("piece-save")
    assertBackAtThePiece()
    onNodeWithTag("plan-piece-wal14").assertTextEquals("WAL 14", "3 strips · bin 7")
  }

  @Test
  fun leavingADialogReturnsToThePiece() = inBothApps {
    tap("piece-cut")
    tap("cut-cancel")
    assertBackAtThePiece()
  }

  /** The plan, the drawing and the steps are made again for the board as it is now. */
  @Test
  fun aSavedCutShowsInThePiecesPlan() = inBothApps {
    tap("piece-cut")
    onNodeWithTag("cut-marked-length").performScrollTo().enterText("30")
    tap("cut-save")
    onNodeWithTag("cut-save").assertDoesNotExist()
    assertBackAtThePiece()
    onNodeWithText("Check that WAL 14 is still on the 6-7/8\" piece", substring = true)
      .assertExists()
    onNodeWithText("Leaves 8/4 × 6-1/4\" × 6-7/8\"", substring = true).assertExists()
  }

  /** Too short now for any strip, it has no place in the plan. */
  @Test
  fun aPieceCutTooShortLeavesThePlan() = inBothApps { platform ->
    tap("piece-cut")
    onNodeWithTag("cut-marked-length").performScrollTo().enterText("20")
    tap("cut-save")
    onNodeWithTag("plan-piece-wal14").assertDoesNotExist()
    onNodeWithTag("piece-details").assertDoesNotExist()
    onNodeWithTag("cut-save").assertDoesNotExist()
    val pieces = (platform.store.rack as RackLoad.Ready).rack.pieces
    assertEquals(inch(20), pieces.single { it.id == "wal14" }.size.length)
  }

  /** The plan is made again without it, and nothing is left open over the design. */
  @Test
  fun aPieceRemovedLeavesThePlan() = inBothApps { platform ->
    tap("piece-remove")
    tap("remove-confirm")
    onNodeWithTag("plan-piece-wal14").assertDoesNotExist()
    onNodeWithTag("piece-details").assertDoesNotExist()
    onNodeWithTag("remove-text").assertDoesNotExist()
    val pieces = (platform.store.rack as RackLoad.Ready).rack.pieces
    assertEquals(listOf("wal14"), pieces.filter { it.removed != null }.map { it.id })
  }

  @Test
  fun thePiecesDetailsCloseWhenASyncTakesItAway() {
    val platform = FakePlatform(storeWith(PlanLumber.w))
    runDesktopComposeUiTest(1400, 900) {
      openInApp(platform)
      openDetails()
      platform.store.changeOutside { rack = RackLoad.Ready(Rack(listOf(PlanLumber.wal9))) }
      awaitUntil { onAllNodesWithTag("piece-details").fetchSemanticsNodes().isEmpty() }
      platform.store.changeOutside { rack = RackLoad.Ready(Rack(PlanLumber.w)) }
      awaitTag("plan-piece-wal14")
      waitForIdle()
      onNodeWithTag("piece-details").assertDoesNotExist()
    }
  }
}
