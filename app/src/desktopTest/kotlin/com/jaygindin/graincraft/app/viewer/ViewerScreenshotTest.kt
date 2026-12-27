package com.jaygindin.graincraft.app.viewer

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntSize
import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.mockupRack
import com.jaygindin.graincraft.app.testutil.screenshotOptions
import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

/** The viewer's navigation and designs on a phone and a tablet, in both themes. */
@OptIn(ExperimentalTestApi::class)
class ViewerScreenshotTest {
  private fun shot(
    name: String,
    size: IntSize,
    platform: () -> FakePlatform = ::platformWithBoards,
    arrange: ComposeUiTest.() -> Unit = {},
  ) {
    for (theme in listOf(ThemeChoice.LIGHT, ThemeChoice.DARK)) {
      val device = platform()
      device.store.settings = device.store.settings.copy(theme = theme)
      viewer(size, device) {
        arrange()
        waitForIdle()
        val file = "screenshots/viewer_${name}_${theme.name.lowercase()}.png"
        onNodeWithTag("viewer-device").captureRoboImage(file, screenshotOptions)
      }
    }
  }

  @Test fun phoneDesigns() = shot("phone_designs", PHONE)

  @Test fun phoneDesignsEmpty() = shot("phone_designs_empty", PHONE, { FakePlatform() })

  @Test
  fun phoneBoard() =
    shot("phone_board", PHONE) { onNodeWithTag("design-card-walnut").performClick() }

  @Test fun tabletDesigns() = shot("tablet_designs", TABLET)

  @Test
  fun tabletBoard() =
    shot("tablet_board", TABLET) { onNodeWithTag("design-card-walnut").performClick() }

  @Test
  fun tabletRack() =
    shot("tablet_rack", TABLET, ::platformWithRack) {
      tap("nav-rack")
      tap("rack-wood-black-walnut")
      tap("rack-row-WAL_4.1")
    }

  private fun platformWithRack() =
    FakePlatform(FakeWorkspaceStore(rack = RackLoad.Ready(mockupRack())))
}
