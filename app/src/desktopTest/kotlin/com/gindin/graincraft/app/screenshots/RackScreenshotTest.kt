package com.gindin.graincraft.app.screenshots

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.AppShell
import com.gindin.graincraft.app.data.AppSettings
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.gindin.graincraft.app.testutil.SCREENSHOT_VERSION
import com.gindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.gindin.graincraft.app.testutil.longRack
import com.gindin.graincraft.app.testutil.mockupRack
import com.gindin.graincraft.app.testutil.openWood
import com.gindin.graincraft.app.testutil.relabelledRack
import com.gindin.graincraft.app.testutil.screenshotOptions
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.started
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.theme.ThemeChoice
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.stock.Rack
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

/** The whole app on the Lumber screen, after [setUp], with the dialog it opens if [dialog]. */
@OptIn(ExperimentalTestApi::class)
internal fun rackShot(
  theme: ThemeChoice,
  name: String,
  dialog: Boolean = false,
  rack: Rack = mockupRack(),
  designs: List<BoardDesign> = emptyList(),
  setUp: ComposeUiTest.() -> Unit = {},
) =
  runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
    val store = FakeWorkspaceStore(AppSettings(theme = theme), rack = RackLoad.Ready(rack))
    designs.forEach { store.designs[it.id] = it }
    setContent { AppShell(FakePlatform(store).graph, version = SCREENSHOT_VERSION) }
    onNodeWithTag("rail-lumber").performClick()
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

/** The Lumber screen while a board in progress holds walnut. */
class RackInUseScreenshotTest {
  /** A board holds both walnut pieces. Its design is saved, so it can be opened. */
  private fun inUse(name: String, details: Boolean, saved: Boolean = true) {
    val board = PreviewExamples.a.copy(id = "end", name = "Walnut end grain")
    val rack = Rack(PlanLumber.w).started(board, "1")
    for (theme in listOf(ThemeChoice.LIGHT, ThemeChoice.DARK)) {
      rackShot(
        theme,
        "${name}_${theme.name.lowercase()}",
        details,
        rack,
        listOf(board).filter { saved },
      ) {
        openWood("black-walnut")
        if (details) onNodeWithTag("rack-row-WAL_14").performClick()
      }
    }
  }

  @Test fun inUse() = inUse("rack_in_use", details = false)

  @Test fun inUseDetails() = inUse("rack_in_use_piece", details = true)

  @Test fun inUseForNoDesign() = inUse("rack_in_use_gone", details = true, saved = false)
}
