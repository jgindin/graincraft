package com.gindin.graincraft.app.screenshots

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.AppShell
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.gindin.graincraft.app.testutil.SCREENSHOT_VERSION
import com.gindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.gindin.graincraft.app.testutil.screenshotOptions
import com.gindin.graincraft.app.ui.library.awaitLumber
import com.gindin.graincraft.app.ui.library.sampleDesign
import com.gindin.graincraft.app.ui.library.walnutBoard
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.started
import com.gindin.graincraft.app.ui.lumber.storeOf
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.theme.ThemeChoice
import com.gindin.graincraft.core.design.PatternKind
import com.gindin.graincraft.core.stock.Rack
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

/** The designs over example W's lumber: one it makes, and others short of one wood or two. */
@OptIn(ExperimentalTestApi::class)
class LibraryLumberScreenshotTest {
  private fun library(theme: ThemeChoice, name: String, rack: Rack = Rack(PlanLumber.w)) =
    runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
      val platform = FakePlatform(storeOf(rack))
      val store = platform.store
      store.settings = store.settings.copy(theme = theme)
      listOf(
          PreviewExamples.a.copy(id = "a", name = "Walnut & Maple Checker"),
          walnutBoard(),
          sampleDesign("c", "Cherry Brick", PatternKind.BRICK),
          PreviewExamples.b.copy(id = "b", name = "Three Wood Stripes"),
        )
        .forEachIndexed { i, design ->
          store.designs[design.id] = design.copy(updatedAtMillis = 1_700_300_000_000 - i)
        }
      setContent { AppShell(platform.graph, version = SCREENSHOT_VERSION) }
      awaitLumber("a")
      waitForIdle()
      onRoot().captureRoboImage("screenshots/$name.png", screenshotOptions)
    }

  @Test fun lumberLight() = library(ThemeChoice.LIGHT, "library_lumber_light")

  @Test fun lumberDark() = library(ThemeChoice.DARK, "library_lumber_dark")

  /** The walnut board is in progress, and the three wood one was built before it. */
  private val started =
    Rack(PlanLumber.w).started(walnutBoard(), "1").let { rack ->
      val built = rack.builds.single().copy(id = "2", designId = "b", pieces = emptyMap())
      rack.copy(builds = rack.builds + built.copy(builtAtMillis = 1_700_200_000_000))
    }

  @Test fun startedLight() = library(ThemeChoice.LIGHT, "library_started_light", started)

  @Test fun startedDark() = library(ThemeChoice.DARK, "library_started_dark", started)
}
