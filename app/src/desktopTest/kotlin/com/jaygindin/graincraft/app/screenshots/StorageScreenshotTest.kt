package com.jaygindin.graincraft.app.screenshots

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.AppShell
import com.jaygindin.graincraft.app.data.AppSettings
import com.jaygindin.graincraft.app.sync.LocalFile
import com.jaygindin.graincraft.app.sync.SyncPaths
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.OWNER
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_VERSION
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.jaygindin.graincraft.app.testutil.screenshotOptions
import com.jaygindin.graincraft.app.testutil.signedInAs
import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class StorageScreenshotTest {
  /** The Settings screen after signing in, scrolled to the storage card. */
  private fun storage(
    theme: ThemeChoice,
    name: String,
    dialog: Boolean = false,
    prepare: FakePlatform.() -> Unit = {},
    after: ComposeUiTest.(FakePlatform) -> Unit = {},
  ) =
    runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
      val platform = FakePlatform(FakeWorkspaceStore(AppSettings(theme = theme)))
      platform.prepare()
      platform.storage.start()
      setContent { AppShell(platform.graph, version = SCREENSHOT_VERSION) }
      onNodeWithTag("rail-settings").performClick()
      onNodeWithTag("storage-drive").performScrollTo().performClick()
      platform.storageHost.browser.complete(signedInAs(OWNER))
      waitForIdle()
      after(platform)
      if (!dialog) onNodeWithTag("settings-open-folder").performScrollTo()
      waitForIdle()
      onAllNodes(isRoot())[if (dialog) 1 else 0].captureRoboImage(
        "screenshots/$name.png",
        screenshotOptions,
      )
    }

  /** Two minutes after the last sync. */
  private fun connected(theme: ThemeChoice, name: String) =
    storage(theme, name) { platform ->
      platform.nowMillis += 125_000
      mainClock.advanceTimeBy(16_000)
    }

  @Test fun connectedLight() = connected(ThemeChoice.LIGHT, "storage_connected_light")

  @Test fun connectedDark() = connected(ThemeChoice.DARK, "storage_connected_dark")

  @Test
  fun folderMissing() =
    storage(
      ThemeChoice.LIGHT,
      "storage_folder_missing_light",
      prepare = { storageHost.boardHere("a", "Walnut") },
    ) { platform ->
      platform.storageHost.remote().apply { files.clear() }.folderExists = false
      onNodeWithTag("storage-sync").performScrollTo().performClick()
      waitForIdle()
      // The notice says the same and would cover the card.
      mainClock.advanceTimeBy(60_000)
    }

  private fun joining(theme: ThemeChoice, name: String) =
    storage(
      theme,
      name,
      dialog = true,
      prepare = {
        storageHost.boardHere("a", "Walnut")
        storageHost.boardThere("b", "Maple")
        storageHost.boardThere("c", "Cherry")
        storageHost.files.files[SyncPaths.SHOP] =
          LocalFile("""{"schemaVersion": 2, "kerf": 2381250, "glue": "Hide glue"}""", 1)
        storageHost.remote().putByHand(SyncPaths.SHOP, """{"schemaVersion": 2, "endTrim": 0}""")
      },
    )

  @Test fun joiningLight() = joining(ThemeChoice.LIGHT, "storage_join_light")

  @Test fun joiningDark() = joining(ThemeChoice.DARK, "storage_join_dark")
}
