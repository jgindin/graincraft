package com.gindin.graincraft.app.ui.rack

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.App
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.enterText
import com.gindin.graincraft.core.stock.Rack
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class CheckPieceDialogTest {
  @Test
  fun checksWithoutAdding() =
    runDesktopComposeUiTest(1280, 1000) {
      val platform = FakePlatform(FakeWorkspaceStore(rack = RackLoad.Ready(Rack())))
      setContent { App(platform.graph) }
      onNodeWithTag("rail-lumber").performClick()
      // Example O: a narrow walnut rip.
      onNodeWithTag("rack-check").performClick()
      onNodeWithTag("piece-wood").performClick()
      onNodeWithTag("piece-wood-black-walnut").performClick()
      onNodeWithTag("piece-surfaced").performClick()
      onNodeWithTag("piece-thickness").enterText("13/16")
      onNodeWithTag("piece-width").enterText("1/2")
      onNodeWithTag("piece-length").enterText("24")
      waitForIdle()
      onNodeWithText("Not worth keeping:").assertExists()
      onNodeWithText("""Narrower than 3/4".""").assertExists()
      onNodeWithTag("piece-width").enterText("3/4")
      waitForIdle()
      onNodeWithText("Worth keeping. Good for:").assertExists()
      onNodeWithText(
          """Face grain: boards up to 3/4" thick, strips up to 3/4" wide and 22" long.""",
        )
        .assertExists()
      onNodeWithText("End grain: panel strips up to 13/16\" × 3/4\".").assertExists()
      onNodeWithTag("piece-count").assertDoesNotExist()
      assertTrue(platform.store.savedRacks.isEmpty())

      onNodeWithTag("check-add-to-rack").performClick()
      waitForIdle()
      onNodeWithTag("piece-add").assertExists()
      onNodeWithTag("piece-width").assertTextContains("3/4\"")
      onNodeWithTag("piece-length").assertTextContains("24\"")
      onNodeWithTag("piece-add").assertTextContains("Adds WAL 1")
    }

  @Test
  fun emptyRackOffersAddAndCheckOnce() =
    runDesktopComposeUiTest(1280, 1000) {
      val platform = FakePlatform(FakeWorkspaceStore(rack = RackLoad.Ready(Rack())))
      setContent { App(platform.graph) }
      onNodeWithTag("rail-lumber").performClick()
      onNodeWithTag("rack-empty").assertExists()
      // The top bar has Add and Check a piece; the empty rack doesn't repeat them.
      onAllNodesWithText("Add").assertCountEquals(1)
      onAllNodesWithText("Check a piece").assertCountEquals(1)
      onNodeWithTag("rack-add").performClick()
      onNodeWithText("Add to Lumber").assertExists()
      onNodeWithTag("piece-add").assertExists()
      onNodeWithText("Cancel").performClick()
      onNodeWithTag("rack-check").performClick()
      onNodeWithTag("check-add-to-rack").assertExists()
    }
}
