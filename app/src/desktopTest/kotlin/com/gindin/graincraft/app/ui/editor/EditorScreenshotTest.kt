package com.gindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.screenshotOptions
import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.stock.StockPiece
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

/** Shows [design] in an editor, runs [setUp], and compares the window with golden [name]. */
@OptIn(ExperimentalTestApi::class)
internal fun editorShot(
  name: String,
  design: BoardDesign,
  dark: Boolean = false,
  width: Int = 1400,
  height: Int = 900,
  pieces: List<StockPiece> = emptyList(),
  planner: LumberPlanner = LumberPlanner(),
  setUp: ComposeUiTest.() -> Unit = {},
) =
  runDesktopComposeUiTest(width, height) {
    withEditor(design, dark = dark, pieces = pieces, planner = planner) {
      setUp()
      waitForIdle()
      onAllNodes(isRoot())[0].captureRoboImage("screenshots/$name.png", screenshotOptions)
    }
  }

@OptIn(ExperimentalTestApi::class)
class EditorScreenshotTest {
  @Test fun checkerboardLight() = editorShot("editor_a_light", PreviewExamples.a)

  @Test fun checkerboardDark() = editorShot("editor_a_dark", PreviewExamples.a, dark = true)

  @Test fun stripesLight() = editorShot("editor_b_light", PreviewExamples.b)

  @Test fun stripesDark() = editorShot("editor_b_dark", PreviewExamples.b, dark = true)

  @Test fun brickLight() = editorShot("editor_c_light", PreviewExamples.c)

  @Test fun brickDark() = editorShot("editor_c_dark", PreviewExamples.c, dark = true)

  @Test
  fun collapsedLayout() =
    editorShot("editor_a_collapsed", PreviewExamples.a, width = 1100, height = 800)

  @Test
  fun buildTab() =
    editorShot("editor_a_build", PreviewExamples.a) {
      onNodeWithTag("tab-build").performClick()
      // The arrangement stage, so the golden shows a diagram in its card.
      onNodeWithTag("stage-6").performScrollTo()
    }

  @Test
  fun lumberTab() =
    editorShot("editor_a_lumber", PreviewExamples.a) { onNodeWithTag("tab-lumber").performClick() }

  /** Stripes with a red oak strip: an end-grain board with issues to show. */
  @Test
  fun issuesTab() =
    editorShot(
      "editor_issues",
      PreviewExamples.a.copy(
        finished = Dimensions(inch(16), inch(10, 1, 2), inch(1, 1, 4)),
        pattern =
          PatternSpec.Stripes(
            List(7) { i ->
              Strip(
                if (i == 3) "red-oak" else if (i % 2 == 0) "black-walnut" else "hard-maple",
                inch(1, 1, 2),
              )
            },
          ),
      ),
    ) {
      onNodeWithTag("tab-issues").performClick()
    }
}
