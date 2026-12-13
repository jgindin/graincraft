package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.jaygindin.graincraft.app.testutil.screenshotOptions
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.PatternSpec
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

private const val COLUMNS = 16
private const val ROWS = 12

/**
 * A blank 16 × 12 grid of 3/4" cells, walnut with maple, on a 16" long × 12" wide board (a typical
 * landscape board). The grid is only the starting point: each card fits its own grid to the board.
 */
private val blank =
  PreviewExamples.g.copy(
    finished = Dimensions(inch(16), inch(12), inch(1, 1, 2)),
    pattern =
      PatternSpec.PixelGrid(
        COLUMNS,
        ROWS,
        listOf("black-walnut", "hard-maple"),
        List(COLUMNS * ROWS) { 0 },
      ),
  )

/** The Pictures dialog over the editor, with the heart chosen. */
@OptIn(ExperimentalTestApi::class)
class PicturesScreenshotTest {
  private fun shot(name: String, dark: Boolean) =
    runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
      withEditor(blank, dark = dark) {
        onNodeWithTag("grid-pictures").performScrollTo().performClick()
        awaitTag("pictures-dialog")
        onNodeWithTag("picture-heart").performClick()
        waitForIdle()
        onAllNodes(isRoot())[0].captureRoboImage("screenshots/$name.png", screenshotOptions)
      }
    }

  @Test fun light() = shot("pictures_dialog_light", dark = false)

  @Test fun dark() = shot("pictures_dialog_dark", dark = true)
}
