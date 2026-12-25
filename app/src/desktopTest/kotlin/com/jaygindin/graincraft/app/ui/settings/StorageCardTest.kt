package com.jaygindin.graincraft.app.ui.settings

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.jaygindin.graincraft.app.App
import com.jaygindin.graincraft.app.sync.LocalFile
import com.jaygindin.graincraft.app.sync.RemoteProblem
import com.jaygindin.graincraft.app.sync.StorageSettings
import com.jaygindin.graincraft.app.sync.SyncPaths
import com.jaygindin.graincraft.app.sync.auth.SignInResult
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.OWNER
import com.jaygindin.graincraft.app.testutil.signedInAs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOTHING_MORE = "Keeps your boards, custom woods and shop setup the same"

@OptIn(ExperimentalTestApi::class)
abstract class StorageCardBase {
  protected fun ComposeUiTest.openSettings(platform: FakePlatform) {
    platform.storage.start()
    setContent { App(platform.graph) }
    onNodeWithTag("rail-settings").performClick()
  }

  protected fun ComposeUiTest.press(tag: String) {
    onNodeWithTag(tag).performScrollTo().performClick()
    waitForIdle()
  }

  protected fun ComposeUiTest.connect(platform: FakePlatform) {
    openSettings(platform)
    press("storage-drive")
    platform.storageHost.browser.complete(signedInAs(OWNER))
    waitForIdle()
  }
}

@OptIn(ExperimentalTestApi::class)
class StorageCardTest : StorageCardBase() {
  @Test
  fun startsOnThisComputer() = runComposeUiTest {
    openSettings(FakePlatform())
    onNodeWithTag("storage-local").assertIsSelected()
    onNodeWithTag("storage-drive").assertIsNotSelected().assertIsEnabled()
    onNodeWithText("$NOTHING_MORE on all your devices").assertExists()
    onNodeWithTag("storage-device-name").assertDoesNotExist()
  }

  @Test
  fun aBuildWithoutRegistrationSaysSo() = runComposeUiTest {
    openSettings(FakePlatform(registered = false))
    onNodeWithTag("storage-drive").assertIsNotEnabled()
    onNodeWithText("This build can't connect to Google Drive").assertExists()
  }

  @Test
  fun signingInCanBeCancelled() = runComposeUiTest {
    openSettings(FakePlatform())
    press("storage-drive")
    onNodeWithTag("storage-drive").assertIsSelected()
    onNodeWithText("Finish signing in in your browser").assertExists()
    press("storage-cancel")
    onNodeWithTag("storage-local").assertIsSelected()
    onNodeWithText("Finish signing in in your browser").assertDoesNotExist()
  }

  @Test
  fun aFailedSignInSaysWhyAndGoesBack() = runComposeUiTest {
    val platform = FakePlatform()
    openSettings(platform)
    press("storage-drive")
    platform.storageHost.browser.complete(SignInResult.TimedOut)
    waitForIdle()
    onNodeWithTag("storage-local").assertIsSelected()
    onNodeWithText("Not connected. Signing in wasn't finished in five minutes.").assertExists()
  }

  @Test
  fun connectedShowsTheAccountAndHowSyncingStands() = runComposeUiTest {
    val platform = FakePlatform()
    connect(platform)
    onNodeWithTag("storage-drive").assertIsSelected()
    onNodeWithText("Signed in as $OWNER").assertExists()
    press("storage-drive")
    assertEquals(1, platform.storageHost.signIns)
    onNodeWithTag("storage-status").assertTextEquals("Up to date, just now")

    platform.storageHost.boardHere("a", "Walnut")
    press("storage-sync")
    assertEquals(listOf("a"), platform.storageHost.namesThere())

    platform.storageHost.remote().failAt = 1
    press("storage-sync")
    onNodeWithTag("storage-status").assertTextEquals("Waiting for a connection")

    press("storage-google-account")
    assertEquals(listOf("https://myaccount.google.com/connections"), platform.browser.openedPages)

    press("storage-local")
    onNodeWithTag("storage-local").assertIsSelected()
    assertEquals(StorageSettings(), platform.storageHost.saved)
  }

  @Test
  fun signInAgainOpensTheBrowserAndIsAlsoANotice() = runComposeUiTest {
    val platform = FakePlatform()
    connect(platform)
    platform.storageHost.remote().apply { failAt = 1 }.problem = RemoteProblem.SIGN_IN
    press("storage-sync")
    onNodeWithTag("storage-status").assertTextEquals("Sign in again")
    onNodeWithText("Sign in to Google Drive again in Settings to keep syncing.").assertExists()
    press("storage-sign-in")
    assertEquals(2, platform.storageHost.signIns)
  }
}

/** What the card and its dialog ask the owner. */
@OptIn(ExperimentalTestApi::class)
class StorageQuestionsTest : StorageCardBase() {
  @Test
  fun aMissingFolderAsksWhatToDo() = runComposeUiTest {
    val platform = FakePlatform()
    platform.storageHost.boardHere("a", "Walnut")
    connect(platform)
    platform.storageHost.remote().apply { files.clear() }.folderExists = false
    press("storage-sync")
    onNodeWithTag("storage-status")
      .assertTextEquals("Your GrainCraft Studio folder is missing from Google Drive")
    onNodeWithTag("storage-leave").assertExists()
    press("storage-upload")
    assertEquals(listOf("a"), platform.storageHost.namesThere())
  }

  @Test
  fun theDeviceNameCanBeEditedAndCleared() = runComposeUiTest {
    val platform = FakePlatform()
    connect(platform)
    onNodeWithTag("storage-device-name").assertTextContains("Laptop")
    onNodeWithTag("storage-device-name").performScrollTo().performTextReplacement("Shed")
    waitForIdle()
    assertEquals("Shed", platform.storageHost.saved.deviceName)
    onNodeWithTag("storage-device-name").performTextReplacement("")
    waitForIdle()
    assertNull(platform.storageHost.saved.deviceName)
  }

  @Test
  fun joiningCountsTheBoardsAndAsksForTheShopSetup() = runComposeUiTest {
    val platform = FakePlatform()
    val host = platform.storageHost
    host.boardHere("a", "Walnut")
    host.boardThere("b", "Maple")
    host.boardThere("c", "Cherry")
    host.files.files[SyncPaths.SHOP] = LocalFile("""{"schemaVersion":2,"kerf":3000000}""", 1)
    host.remote().putByHand(SyncPaths.SHOP, """{"schemaVersion":2,"kerf":6350000}""")
    connect(platform)
    onNodeWithText("Drive has 2 boards and this computer has 1. They will be combined.")
      .assertExists()
    onNodeWithText("Saw kerf").assertExists()
    onNodeWithTag("join-shop-here").assertIsNotSelected()
    onNodeWithTag("join-shop-drive").assertIsNotSelected()
    onNodeWithTag("join-connect").assertIsNotEnabled()

    onNodeWithTag("join-shop-drive").performClick().assertIsSelected()
    onNodeWithTag("join-connect").performClick()
    waitForIdle()
    assertTrue("6350000" in host.files.files.getValue(SyncPaths.SHOP).text)
    assertEquals(listOf("a", "b", "c", "shop-profile"), host.namesThere())
  }
}
