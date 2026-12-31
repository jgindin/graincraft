package com.gindin.graincraft.app.viewer

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import com.gindin.graincraft.app.testutil.screenshotOptions
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.showCuts
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.stock.StockPiece
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

/** The board screen on a phone and in the detail pane of a tablet, in both themes. */
@OptIn(ExperimentalTestApi::class)
class BoardScreenshotTest {
  private fun shot(
    name: String,
    design: BoardDesign,
    tab: String,
    width: Int = PHONE_WIDTH,
    height: Int = PHONE_HEIGHT,
    pieces: List<StockPiece> = emptyList(),
    setUp: ComposeUiTest.() -> Unit = {},
  ) {
    for (dark in listOf(false, true)) {
      board(
        design,
        dark,
        onBack = if (width == PHONE_WIDTH) ({}) else null,
        width = width,
        height = height,
        pieces = pieces,
      ) {
        open(tab)
        setUp()
        waitForIdle()
        val file = "screenshots/viewer_${name}_${if (dark) "dark" else "light"}.png"
        onAllNodes(isRoot())[0].captureRoboImage(file, screenshotOptions)
      }
    }
  }

  @Test fun phonePreview() = shot("phone_preview", PreviewExamples.a, "preview")

  @Test fun phoneBuild() = shot("phone_build", PreviewExamples.a, "build")

  @Test fun phoneLumber() = shot("phone_lumber", PreviewExamples.a, "lumber")

  /** Example W: the walnut comes from two pieces, and the maple is to buy. */
  @Test
  fun phonePlannedLumber() =
    shot("phone_lumber_plan", PreviewExamples.a, "lumber", pieces = PlanLumber.w) {
      showCuts(PlanLumber.wal14)
    }

  @Test fun phoneIssues() = shot("phone_issues", oak, "issues")

  @Test fun tabletPreview() = shot("tablet_preview", PreviewExamples.a, "preview", 840, 800)
}
