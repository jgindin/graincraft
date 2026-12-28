package com.gindin.graincraft.app.ui.rack

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.App
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.mockupRack
import com.gindin.graincraft.app.testutil.openWood
import com.gindin.graincraft.app.testutil.relabelledRack
import com.gindin.graincraft.app.testutil.stockPiece
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.core.stock.Rack
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class RackScreenTest {
  private fun open(rack: RackLoad, test: ComposeUiTest.(FakePlatform) -> Unit) =
    runDesktopComposeUiTest(1280, 800) {
      val platform = FakePlatform(FakeWorkspaceStore(rack = rack, clock = { 9L }))
      setContent { App(platform.graph) }
      onNodeWithTag("rail-lumber").performClick()
      waitForIdle()
      test(platform)
    }

  @Test
  fun woodRowsOpenInPlace() =
    open(RackLoad.Ready(mockupRack())) {
      onNode(hasText("Lumber") and hasAnyAncestor(hasTestTag("screen-lumber"))).assertExists()
      // Each wood is one row until it is opened.
      onNodeWithTag("rack-row-CHE_1").assertDoesNotExist()
      onNodeWithTag("rack-total-american-cherry", useUnmergedTree = true)
        .assertTextEquals("1.3 BF 12.37")
      onNodeWithTag("rack-total-black-walnut", useUnmergedTree = true).assertTextEquals("0.5 BF")
      onNodeWithText("2 pieces").assertExists()
      onNodeWithTag("rack-wood-mark-american-cherry", useUnmergedTree = true).assertDoesNotExist()
      onNodeWithTag("rack-wood-mark-black-walnut", useUnmergedTree = true).performMouseInput {
        moveTo(Offset(4f, 4f))
      }
      waitForIdle()
      onNode(hasText("1 piece to review")).assertExists()
      onNodeWithTag("rack-total-all").assertTextEquals("All 3 pieces 1.8 BF 12.37")
      openWood("black-walnut")
      onNodeWithTag("rack-row-CHE_1").assertDoesNotExist()
      openWood("american-cherry")
      onNodeWithTag("rack-row-CHE_1").assertExists()
      onNodeWithTag("rack-row-WAL_4").assertExists()
      onNodeWithTag("rack-row-WAL_3").assertDoesNotExist()
      onNodeWithText("4/4 × 6-1/4\" × 30\" rough · top shelf").assertExists()
      onNodeWithText("12.37").assertExists()
      onNodeWithTag("rack-mark-WAL_4.1", useUnmergedTree = true).assertExists()
      onNodeWithTag("rack-mark-WAL_4", useUnmergedTree = true).assertDoesNotExist()
      onNodeWithTag("rack-mark-WAL_4.1", useUnmergedTree = true).performMouseInput {
        moveTo(Offset(4f, 4f))
      }
      waitForIdle()
      onNode(hasText("Not worth keeping")).assertExists()
      // Clicking an open wood closes it.
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_4").assertDoesNotExist()
    }

  @Test
  fun searchAndShowRemoved() =
    open(RackLoad.Ready(mockupRack())) {
      onNodeWithTag("rack-search").performTextReplacement("bin 2")
      waitForIdle()
      onNodeWithTag("rack-wood-american-cherry").assertDoesNotExist()
      onNodeWithTag("rack-row-WAL_4.1").assertExists()
      onNodeWithTag("rack-search").performTextReplacement("")
      waitForIdle()
      onNodeWithTag("rack-row-WAL_4.1").assertDoesNotExist()
      // The label toggles the box as well as the box itself.
      onNodeWithText("Show removed").performClick()
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_3").assertTextContains("Used", substring = true)
    }

  @Test
  fun selectingARowShowsItsDetails() =
    open(RackLoad.Ready(mockupRack())) {
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_4.1").performClick()
      waitForIdle()
      onNodeWithText("Cut from WAL 4").assertExists()
      onNodeWithText("Too short: parts are milled at least 12\" long.").assertExists()
      onNodeWithTag("piece-close").performClick()
      onNodeWithTag("rack-row-WAL_4").performClick()
      waitForIdle()
      onNodeWithText("Cut into WAL 4.1").assertExists()
    }

  @Test
  fun settingsAreOnTheShopScreen() =
    open(RackLoad.Ready(mockupRack())) {
      onNodeWithTag("rack-shortest-keep").assertDoesNotExist()
      onNodeWithTag("rack-rough-allowance").assertDoesNotExist()
    }

  @Test
  fun unknownWoodAndMarks() {
    val size = surfaced(inch(1), inch(3), inch(20))
    val rack =
      Rack(
        pieces =
          listOf(
            stockPiece("o", "OLIV 1", "custom-olive", size),
            stockPiece("a", "WAL 3", "black-walnut", size),
            stockPiece("b", "WAL 3", "black-walnut", size, parentId = "gone"),
          ),
        codes = mapOf("custom-olive" to "OLIV"),
      )
    open(RackLoad.Ready(rack)) {
      onNodeWithText("Unknown wood (OLIV)").assertExists()
      openWood("custom-olive")
      openWood("black-walnut")
      onNodeWithTag("rack-row-OLIV_1").performClick()
      waitForIdle()
      onNodeWithText("Wood unknown: rating not checked.").assertExists()
      onNodeWithTag("piece-close").performClick()
      onNode(
          hasText(
            """1" × 3" × 20" · Another piece has this label; relabel one · cut from a piece """ +
              "no longer in the file",
          ),
        )
        .assertExists()
    }
  }

  @Test
  fun aLongRackShowsAScrollbar() =
    open(RackLoad.Ready(mockupRack())) {
      onNodeWithTag("rack-list-scrollbar").assertExists()
    }

  @Test
  fun emptyRack() =
    open(RackLoad.Ready(Rack())) {
      onNodeWithTag("rack-empty").assertExists()
      onNodeWithTag("rack-list").assertDoesNotExist()
    }

  @Test
  fun newerRackIsLocked() =
    open(RackLoad.Newer) {
      onNodeWithText(
          "Your rack was saved by a newer version of GrainCraft Studio. Update the app to see " +
            "and change it.",
        )
        .assertExists()
      onNodeWithTag("rack-rough-allowance").assertDoesNotExist()
    }

  @Test
  fun unreadableRackStartsNewOnlyWhenConfirmed() =
    open(RackLoad.Unreadable("rack.json")) { platform ->
      onNodeWithTag("rack-unreadable").assertTextContains("rack.json", substring = true)
      onNodeWithTag("rack-start-new").performClick()
      onNodeWithTag("rack-start-new-text")
        .assertTextContains("may repeat labels already pencilled", substring = true)
      onNodeWithText("Cancel").performClick()
      assertIs<RackLoad.Unreadable>(platform.store.rack)
      onNodeWithTag("rack-start-new").performClick()
      onNodeWithTag("rack-start-new-confirm").performClick()
      waitForIdle()
      assertIs<RackLoad.Ready>(platform.store.rack)
      onNodeWithTag("rack-kept-file")
        .assertTextEquals("The unreadable rack file is kept as rack.unreadable-9.json.")
      onNodeWithTag("rack-empty").assertExists()
    }

  @Test
  fun aBoardWithANewLabelSaysSoUntilDone() =
    open(RackLoad.Ready(relabelledRack())) { platform ->
      onNodeWithText("2 pieces · 2 to relabel").assertExists()
      onNodeWithText("Show removed").performClick()
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_4")
        .assertTextContains("Relabel this board: WAL 2 is now WAL 4", substring = true)
      onNodeWithTag("rack-relabel-done-WAL_3").assertDoesNotExist()
      onNodeWithTag("rack-relabel-done-WAL_4").performClick()
      waitForIdle()
      onNodeWithTag("rack-relabel-done-WAL_4").assertDoesNotExist()
      onNodeWithText("2 pieces · 1 to relabel").assertExists()
      val pieces = assertIs<RackLoad.Ready>(platform.store.rack).rack.pieces
      assertNull(pieces.single { it.id == "wal-4" }.relabelFrom)
      onNodeWithTag("rack-row-WAL_4.1").performClick()
      waitForIdle()
      onNode(
          hasText("Relabel this board: WAL 2.1 is now WAL 4.1") and
            hasAnyAncestor(hasTestTag("piece-details")),
        )
        .assertExists()
    }
}
