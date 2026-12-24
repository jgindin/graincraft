package com.jaygindin.graincraft.app.viewer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import com.jaygindin.graincraft.app.testutil.screenshotOptions
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.design.BoardDesign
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
  ) {
    for (dark in listOf(false, true)) {
      board(
        design,
        dark,
        onBack = if (width == PHONE_WIDTH) ({}) else null,
        width = width,
        height = height,
      ) {
        open(tab)
        val file = "screenshots/viewer_${name}_${if (dark) "dark" else "light"}.png"
        onAllNodes(isRoot())[0].captureRoboImage(file, screenshotOptions)
      }
    }
  }

  @Test fun phonePreview() = shot("phone_preview", PreviewExamples.a, "preview")

  @Test fun phoneBuild() = shot("phone_build", PreviewExamples.a, "build")

  @Test fun phoneLumber() = shot("phone_lumber", PreviewExamples.a, "lumber")

  @Test fun phoneIssues() = shot("phone_issues", oak, "issues")

  @Test fun tabletPreview() = shot("tablet_preview", PreviewExamples.a, "preview", 840, 800)
}
