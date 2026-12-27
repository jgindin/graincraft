package com.jaygindin.graincraft.app.screenshots

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.AppShell
import com.jaygindin.graincraft.app.data.AppSettings
import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_VERSION
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.jaygindin.graincraft.app.testutil.longRack
import com.jaygindin.graincraft.app.testutil.mockupRack
import com.jaygindin.graincraft.app.testutil.openWood
import com.jaygindin.graincraft.app.testutil.relabelledRack
import com.jaygindin.graincraft.app.testutil.screenshotOptions
import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import com.jaygindin.graincraft.core.stock.Rack
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

/** The whole app on the Rack screen, after [setUp], with the dialog it opens if [dialog]. */
@OptIn(ExperimentalTestApi::class)
internal fun rackShot(
  theme: ThemeChoice,
  name: String,
  dialog: Boolean = false,
  rack: Rack = mockupRack(),
  setUp: ComposeUiTest.() -> Unit = {},
) =
  runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
    val store = FakeWorkspaceStore(AppSettings(theme = theme), rack = RackLoad.Ready(rack))
    setContent { AppShell(FakePlatform(store).graph, version = SCREENSHOT_VERSION) }
    onNodeWithTag("rail-rack").performClick()
    setUp()
    waitForIdle()
    // A dialog is its own root; its layer is drawn over the whole window.
    onAllNodes(isRoot())[if (dialog) 1 else 0].captureRoboImage(
      "screenshots/$name.png",
      screenshotOptions,
    )
  }

class RackScreenshotTest {
  private fun details(theme: ThemeChoice, name: String) =
    rackShot(theme, name, dialog = true) {
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_4.1").performClick()
    }

  @Test fun rackLight() = rackShot(ThemeChoice.LIGHT, "rack_light")

  @Test fun rackDark() = rackShot(ThemeChoice.DARK, "rack_dark")

  // An open wood longer than the screen shows the list's scrollbar.
  @Test
  fun longRackLight() =
    rackShot(ThemeChoice.LIGHT, "rack_long_light", rack = longRack()) { openWood("black-walnut") }

  @Test
  fun longRackDark() =
    rackShot(ThemeChoice.DARK, "rack_long_dark", rack = longRack()) { openWood("black-walnut") }

  @Test fun pieceDetailsLight() = details(ThemeChoice.LIGHT, "rack_piece_light")

  @Test fun pieceDetailsDark() = details(ThemeChoice.DARK, "rack_piece_dark")

  private fun relabel(theme: ThemeChoice, name: String) =
    rackShot(theme, name, rack = relabelledRack()) { openWood("black-walnut") }

  @Test fun relabelLight() = relabel(ThemeChoice.LIGHT, "rack_relabel_light")

  @Test fun relabelDark() = relabel(ThemeChoice.DARK, "rack_relabel_dark")
}
