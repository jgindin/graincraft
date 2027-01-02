package com.gindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.gindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.gindin.graincraft.app.testutil.screenshotOptions
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.stock.StockPiece
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

private const val CARDS = 4

/** The Suggest woods dialog over the editor, once every card has its preview. */
@OptIn(ExperimentalTestApi::class)
class SuggestWoodsScreenshotTest {
  private fun shot(name: String, dark: Boolean, pieces: List<StockPiece> = emptyList()) =
    runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
      withEditor(PreviewExamples.a, dark = dark, pieces = pieces) {
        onNodeWithTag("suggest-woods").performScrollTo().performClick()
        awaitTag("suggest-dialog")
        repeat(CARDS) { i ->
          awaitUntil {
            onAllNodesWithTag("suggest-preview-$i", useUnmergedTree = true)
              .fetchSemanticsNodes()
              .isNotEmpty()
          }
        }
        waitForIdle()
        onAllNodes(isRoot())[0].captureRoboImage("screenshots/$name.png", screenshotOptions)
      }
    }

  @Test fun light() = shot("suggest_woods_light", dark = false)

  @Test fun dark() = shot("suggest_woods_dark", dark = true)

  @Test fun lumberLight() = shot("suggest_woods_lumber_light", dark = false, pieces = lumber)

  @Test fun lumberDark() = shot("suggest_woods_lumber_dark", dark = true, pieces = lumber)

  private companion object {
    /** All the lumber for the board in walnut and maple, and for none of the others. */
    val lumber = PlanLumber.w + PlanLumber.map2
  }
}
