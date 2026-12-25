package com.jaygindin.graincraft.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.OWNER
import com.jaygindin.graincraft.app.testutil.signedInAs
import com.jaygindin.graincraft.app.ui.editor.openInApp
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the app says when two devices changed the same board. */
@OptIn(ExperimentalTestApi::class)
class AppSyncNoticeTest {
  private val platform = FakePlatform()
  private val host = platform.storageHost

  /** Connects, then changes board [id] on both sides and syncs. */
  private fun ComposeUiTest.conflictOn(id: String) {
    host.boardHere(id, "Board")
    platform.storage.start()
    platform.storage.connect()
    host.browser.complete(signedInAs(OWNER))
    waitForIdle()
    host.boardHere(id, "Mine")
    host.boardThere(id, "Theirs")
    platform.storage.syncing.syncNow()
    waitForIdle()
    assertEquals(2, host.files.files.size)
  }

  private val text =
    "“Mine” was also changed on another device. " +
      "This device's version is now “Mine (from Laptop)”."

  @Test
  fun aCopyOfABoardThatIsNotOpenIsANotice() = runComposeUiTest {
    openInApp(platform)
    conflictOn("other")
    onNodeWithText(text).assertExists()
  }

  @Test
  fun theOpenBoardsEditorSpeaksForItself() = runComposeUiTest {
    openInApp(platform)
    conflictOn("a")
    onNodeWithText(text).assertDoesNotExist()
    assertEquals(emptyList(), platform.store.notices.pending.value)
  }
}
