package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.jaygindin.graincraft.app.testutil.screenshotOptions
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

private const val CARDS = 4

/** The Suggest woods dialog over the editor, once every card has its preview. */
@OptIn(ExperimentalTestApi::class)
class SuggestWoodsScreenshotTest {
  private fun shot(name: String, dark: Boolean) =
    runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
      withEditor(PreviewExamples.a, dark = dark) {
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
}
