package com.jaygindin.graincraft.app.viewer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.jaygindin.graincraft.app.sync.RemoteProblem
import com.jaygindin.graincraft.app.testutil.OWNER
import com.jaygindin.graincraft.app.testutil.signedInAs
import kotlin.test.Test
import kotlin.test.assertTrue

/** Google Drive as the phone app shows it. */
@OptIn(ExperimentalTestApi::class)
class ViewerSyncTest {
  @Test
  fun connectingSpeaksOfThisDevice() {
    val platform = platformWithBoards()
    platform.storageHost.boardHere("a", "Walnut")
    platform.storageHost.boardThere("b", "Maple")
    viewer(PHONE, platform) {
      tap("nav-settings")
      onNodeWithTag("storage-drive").performScrollTo()
      tap("storage-drive")
      onNodeWithText("Finish signing in").assertIsDisplayed()
      platform.storageHost.browser.complete(signedInAs(OWNER))
      waitForIdle()
      onNodeWithText("Drive has 1 board and this device has 1. They will be combined.")
        .assertIsDisplayed()
      tap("join-connect")
      onNodeWithTag("storage-drive").assertIsSelected()
      onNodeWithTag("storage-status").assertTextEquals("Up to date, just now")
      onAllNodesWithText("computer", substring = true, ignoreCase = true).assertCountEquals(0)
    }
  }

  @Test
  fun whatASyncReportsIsShown() {
    val platform = platformWithBoards()
    platform.storage.connect()
    platform.storageHost.browser.complete(signedInAs(OWNER))
    platform.storageHost.remote().apply { failAt = 1 }.problem = RemoteProblem.FULL
    viewer(PHONE, platform) {
      platform.storage.syncing.syncNow()
      waitUntilExactlyOneExists(
        hasText("Google Drive is full, so your changes stay on this device."),
      )
    }
  }

  @Test
  fun anOpenBoardFollowsASync() {
    val platform = platformWithBoards()
    viewer(PHONE, platform) {
      tap("design-card-oak")
      platform.store.changeOutside {
        designs["oak"] = checkNotNull(designs["oak"]).copy(name = "Renamed on the desktop")
      }
      waitUntilExactlyOneExists(hasTestTag("board-name") and hasText("Renamed on the desktop"))
    }
  }

  @Test
  fun startingTheAppEmptiesOldTrash() {
    val platform = platformWithBoards()
    platform.store.trash["old"] = checkNotNull(platform.store.designs["oak"]) to 0L
    viewer(PHONE, platform) { assertTrue(platform.store.trash.isEmpty()) }
  }
}
