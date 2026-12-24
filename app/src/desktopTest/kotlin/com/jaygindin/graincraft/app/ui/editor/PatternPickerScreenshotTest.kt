package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.jaygindin.graincraft.app.testutil.screenshotOptions
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.PatternKind
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

/** The picker dialog over the editor, once every card shows its board or why it has none. */
@OptIn(ExperimentalTestApi::class)
class PatternPickerScreenshotTest {
  private fun shot(name: String, design: BoardDesign, dark: Boolean) =
    runDesktopComposeUiTest(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT) {
      withEditor(design, dark = dark) {
        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        // A card shows its board, or the reason it can't be built.
        PatternKind.entries.forEach { kind ->
          awaitUntil {
            listOf("pattern-thumbnail", "pattern-error").any { shown ->
              onAllNodesWithTag("$shown-${kind.tagName}", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
            }
          }
        }
        waitForIdle()
        onAllNodes(isRoot())[0].captureRoboImage("screenshots/$name.png", screenshotOptions)
      }
    }

  @Test fun endGrainLight() = shot("pattern_picker_light", PreviewExamples.a, dark = false)

  @Test fun endGrainDark() = shot("pattern_picker_dark", PreviewExamples.a, dark = true)

  /** Edge grain: the end-grain-only patterns are dimmed with their reason. */
  @Test fun edgeGrainLight() = shot("pattern_picker_edge_light", PreviewExamples.b, dark = false)
}
