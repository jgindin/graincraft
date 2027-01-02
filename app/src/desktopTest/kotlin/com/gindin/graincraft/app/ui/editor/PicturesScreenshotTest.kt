package com.gindin.graincraft.app.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.gindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.gindin.graincraft.app.testutil.screenshotOptions
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.PatternSpec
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

/**
 * The Pictures dialog over the editor, with the heart chosen, "JG" typed as initials, or the finer
 * Star of David chosen with its warning.
 */
@OptIn(ExperimentalTestApi::class)
class PicturesScreenshotTest {
  private fun shot(name: String, dark: Boolean, choose: ComposeUiTest.() -> Unit) =
    runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
      withEditor(blank, dark = dark) {
        onNodeWithTag("grid-pictures").performScrollTo().performClick()
        awaitTag("pictures-dialog")
        choose()
        waitForIdle()
        onAllNodes(isRoot())[0].captureRoboImage("screenshots/$name.png", screenshotOptions)
      }
    }

  private val heart: ComposeUiTest.() -> Unit = { onNodeWithTag("picture-heart").performClick() }

  private val initials: ComposeUiTest.() -> Unit = {
    onNodeWithTag("picture-initials-text").performScrollTo().performTextInput("JG")
  }

  private val finerStar: ComposeUiTest.() -> Unit = {
    // The pointer leaves the row, which would otherwise look hovered over.
    onNodeWithTag("picture-star_of_david-finer").performClick().performMouseInput {
      moveTo(Offset(-4f, -4f))
    }
  }

  @Test fun light() = shot("pictures_dialog_light", dark = false, heart)

  @Test fun dark() = shot("pictures_dialog_dark", dark = true, heart)

  @Test fun initialsLight() = shot("pictures_initials_light", dark = false, initials)

  @Test fun initialsDark() = shot("pictures_initials_dark", dark = true, initials)

  @Test fun finerStarLight() = shot("pictures_star_finer_light", dark = false, finerStar)

  @Test fun finerStarDark() = shot("pictures_star_finer_dark", dark = true, finerStar)
}
