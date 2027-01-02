package com.gindin.graincraft.app.screenshots

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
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
import com.gindin.graincraft.app.testutil.screenshotOptions
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.started
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.theme.ThemeChoice
import com.gindin.graincraft.app.viewer.PHONE
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.app.viewer.viewer
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.stock.Rack
import io.github.takahirom.roborazzi.captureRoboImage

/** Pictures of the whole app at a board's Lumber tab, in both themes. */
@OptIn(ExperimentalTestApi::class)
abstract class BoardScreenshots {
  protected val a = PreviewExamples.a.copy(id = "a", name = "Walnut & Maple Checker")
  protected val inProgress =
    Rack(PlanLumber.w).started(a, "1").let { it.copy(pieces = it.pieces + PlanLumber.map2) }

  private fun platform(rack: Rack, theme: ThemeChoice, design: BoardDesign): FakePlatform {
    val store = FakeWorkspaceStore(AppSettings(theme = theme), rack = RackLoad.Ready(rack))
    return FakePlatform(store).also { it.store.designs["a"] = design }
  }

  protected fun desktop(
    name: String,
    rack: Rack,
    dialog: Boolean = false,
    design: BoardDesign = a,
    setUp: ComposeUiTest.() -> Unit,
  ) {
    for (theme in THEMES) {
      runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
        setContent { AppShell(platform(rack, theme, design).graph, version = SCREENSHOT_VERSION) }
        awaitTag("design-card-a")
        onNodeWithTag("design-card-a").performClick()
        awaitTag("tab-lumber")
        tap("tab-lumber")
        // The plan, or that it is for an earlier version.
        awaitUntil { PLANNED.any { onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() } }
        setUp()
        capture(name, theme, dialog)
      }
    }
  }

  protected fun phone(
    name: String,
    rack: Rack,
    dialog: Boolean = false,
    setUp: ComposeUiTest.() -> Unit = {},
  ) {
    for (theme in THEMES) {
      viewer(PHONE, platform(rack, theme, a), turns = false) {
        tap("design-card-a")
        tap("tab-lumber")
        setUp()
        capture("viewer_phone_$name", theme, dialog)
      }
    }
  }

  private fun ComposeUiTest.capture(name: String, theme: ThemeChoice, dialog: Boolean) {
    waitForIdle()
    // A dialog is its own root; its layer is drawn over the whole window.
    onAllNodes(isRoot())[if (dialog) 1 else 0].captureRoboImage(
      "screenshots/${name}_${theme.name.lowercase()}.png",
      screenshotOptions,
    )
  }
}

private val THEMES = listOf(ThemeChoice.LIGHT, ThemeChoice.DARK)
private val PLANNED = listOf("lumber-hard-maple-8", "lumber-nothing", "board-stale")
