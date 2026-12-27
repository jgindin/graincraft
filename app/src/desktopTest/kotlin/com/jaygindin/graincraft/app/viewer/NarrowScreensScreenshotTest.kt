package com.jaygindin.graincraft.app.viewer

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.jaygindin.graincraft.app.data.AppSettings
import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.OWNER
import com.jaygindin.graincraft.app.testutil.mockupRack
import com.jaygindin.graincraft.app.testutil.relabelledRack
import com.jaygindin.graincraft.app.testutil.screenshotOptions
import com.jaygindin.graincraft.app.testutil.signedInAs
import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import com.jaygindin.graincraft.core.stock.Rack
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

/** The screens shared with the desktop, at a phone's width and in both themes. */
@OptIn(ExperimentalTestApi::class)
class NarrowScreensScreenshotTest {
  @Test fun woods() = shot("woods") { tap("nav-woods") }

  @Test
  fun wood() =
    shot("wood") {
      tap("nav-woods")
      tap("wood-row-black-walnut")
    }

  @Test
  fun customWood() =
    shot("custom_wood", dialog = true) {
      tap("nav-woods")
      tap("woods-add-custom")
    }

  @Test fun shop() = shot("shop") { tap("nav-shop") }

  @Test fun settings() = shot("settings") { tap("nav-settings") }

  @Test
  fun settingsConnected() =
    shot("settings_connected", connected = true) {
      tap("nav-settings")
      onNodeWithTag("storage-google-account").performScrollTo()
    }
}

/** The same for the rack and its dialogs. */
@OptIn(ExperimentalTestApi::class)
class NarrowRackScreenshotTest {
  @Test
  fun rack() =
    shot("rack") {
      tap("nav-rack")
      tap("rack-wood-black-walnut")
    }

  @Test
  fun rackRelabel() =
    shot("rack_relabel", rack = relabelledRack()) {
      tap("nav-rack")
      tap("rack-wood-black-walnut")
    }

  @Test
  fun rackPiece() =
    shot("rack_piece", dialog = true) {
      tap("nav-rack")
      tap("rack-wood-black-walnut")
      tap("rack-row-WAL_4.1")
    }

  @Test
  fun rackAdd() =
    shot("rack_add", dialog = true) {
      tap("nav-rack")
      tap("rack-add")
    }

  @Test
  fun rackCheck() =
    shot("rack_check", dialog = true) {
      tap("nav-rack")
      tap("rack-check")
    }

  @Test
  fun rackCut() =
    shot("rack_cut", dialog = true) {
      tap("nav-rack")
      tap("rack-wood-black-walnut")
      tap("rack-row-WAL_4")
      tap("piece-cut")
    }

  @Test
  fun rackReview() =
    shot("rack_review", dialog = true) {
      tap("nav-rack")
      tap("rack-review")
    }

  @Test
  fun rackEdit() =
    shot("rack_edit", dialog = true) {
      tap("nav-rack")
      tap("rack-wood-black-walnut")
      tap("rack-row-WAL_4")
      tap("piece-edit")
    }
}

@OptIn(ExperimentalTestApi::class)
private fun shot(
  name: String,
  dialog: Boolean = false,
  rack: Rack = mockupRack(),
  connected: Boolean = false,
  arrange: ComposeUiTest.() -> Unit,
) {
  for (theme in listOf(ThemeChoice.LIGHT, ThemeChoice.DARK)) {
    val store = FakeWorkspaceStore(AppSettings(theme = theme), rack = RackLoad.Ready(rack))
    val platform = FakePlatform(store, registered = connected)
    if (connected) {
      platform.storage.connect()
      platform.storageHost.browser.complete(signedInAs(OWNER))
    }
    viewer(PHONE, platform, turns = false) {
      arrange()
      waitForIdle()
      // A dialog is its own root; its layer is drawn over the whole window.
      onAllNodes(isRoot())[if (dialog) 1 else 0].captureRoboImage(
        "screenshots/viewer_phone_${name}_${theme.name.lowercase()}.png",
        screenshotOptions,
      )
    }
  }
}
