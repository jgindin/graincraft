package com.jaygindin.graincraft.app.screenshots

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.AppShell
import com.jaygindin.graincraft.app.data.AppSettings
import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_VERSION
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.jaygindin.graincraft.app.testutil.enterText
import com.jaygindin.graincraft.app.testutil.mockupRack
import com.jaygindin.graincraft.app.testutil.screenshotOptions
import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class RackScreenshotTest {
  private fun shot(
    theme: ThemeChoice,
    name: String,
    dialog: Boolean = false,
    setUp: ComposeUiTest.() -> Unit = {},
  ) =
    runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
      val store =
        FakeWorkspaceStore(AppSettings(theme = theme), rack = RackLoad.Ready(mockupRack()))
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

  private fun details(theme: ThemeChoice, name: String) =
    shot(theme, name, dialog = true) { onNodeWithTag("rack-row-WAL_4.1").performClick() }

  private fun add(theme: ThemeChoice, name: String) =
    shot(theme, name, dialog = true) {
      onNodeWithTag("rack-add").performClick()
      onNodeWithTag("piece-wood").performClick()
      onNodeWithTag("piece-wood-black-walnut").performClick()
      onNodeWithTag("piece-surfaced").performClick()
      onNodeWithTag("piece-thickness").enterText("13/16")
      onNodeWithTag("piece-width").enterText("2 1/2")
      onNodeWithTag("piece-length").enterText("20")
      onNodeWithTag("piece-location").performTextReplacement("offcut bin 2")
    }

  @Test fun rackLight() = shot(ThemeChoice.LIGHT, "rack_light")

  @Test fun rackDark() = shot(ThemeChoice.DARK, "rack_dark")

  @Test fun pieceDetailsLight() = details(ThemeChoice.LIGHT, "rack_piece_light")

  @Test fun pieceDetailsDark() = details(ThemeChoice.DARK, "rack_piece_dark")

  @Test fun addLight() = add(ThemeChoice.LIGHT, "rack_add_light")

  @Test fun addDark() = add(ThemeChoice.DARK, "rack_add_dark")
}
