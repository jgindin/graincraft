package com.jaygindin.graincraft.app.ui.diagram

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.testutil.InstantDiagrams
import com.jaygindin.graincraft.app.testutil.screenshotOptions
import com.jaygindin.graincraft.app.ui.editor.BuildTab
import com.jaygindin.graincraft.app.ui.editor.RESULTS_PANE_WIDTH
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.guide.Stage
import com.jaygindin.graincraft.core.guide.StageKind
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test

/**
 * Each stage diagram of example A on its own, and the crowded diagrams of examples D and F in the
 * Build tab's narrow pane.
 */
@OptIn(ExperimentalTestApi::class)
class DiagramScreenshotTest {
  @Test
  fun stageDiagramsOfA() {
    val compiled = PreviewExamples.compile(PreviewExamples.a)
    for (stage in compiled.stages) {
      val diagram = stage.diagram ?: continue
      runDesktopComposeUiTest(900, 700) {
        setContent {
          GrainCraftTheme(dark = false) {
            Surface {
              InstantDiagrams { DiagramCanvas(diagram, Modifier.padding(Spacing.lg).width(860.dp)) }
            }
          }
        }
        waitForIdle()
        onAllNodes(isRoot())[0].captureRoboImage(
          "screenshots/diagram_a_stage_${stage.number}.png",
          screenshotOptions,
        )
      }
    }
  }

  /** Example D's bevel rip, whose measurements crowd, in the Build tab's 380 dp pane. */
  @Test
  fun bevelRipOfDInTheBuildTab() =
    stageInBuildTab(PreviewExamples.d, "d_bevel") { it.kind == StageKind.RIP_BEVELS }

  /** Example F's glue-up, with a label on every strip, in the Build tab's 380 dp pane. */
  @Test
  fun glueUpOfFInTheBuildTab() =
    stageInBuildTab(PreviewExamples.f, "f_glue") { it.kind == StageKind.GLUE_PANELS }

  /** Example A's crosscut, a long strip with its slices marked, in the Build tab's pane. */
  @Test
  fun crosscutOfAInTheBuildTab() =
    stageInBuildTab(PreviewExamples.a, "a_crosscut") { it.kind == StageKind.CROSSCUT }

  /** Example E's chevron diagram with the most in it, in the Build tab's pane. */
  @Test fun busiestOfEInTheBuildTab() = busiestInBuildTab(PreviewExamples.e, "e_busiest")

  /** Example G's pixel grid diagram with the most in it, in the Build tab's pane. */
  @Test fun busiestOfGInTheBuildTab() = busiestInBuildTab(PreviewExamples.g, "g_busiest")

  /** Example H's chaotic diagram with the most in it, in the Build tab's pane. */
  @Test fun busiestOfHInTheBuildTab() = busiestInBuildTab(PreviewExamples.h, "h_busiest")

  /** E's arrangement in the dark theme, so its scrollbar is seen to show on a dark surface. */
  @Test
  fun busiestOfEInTheBuildTabDark() = busiestInBuildTab(PreviewExamples.e, "e_busiest_dark", true)

  private fun busiestInBuildTab(design: BoardDesign, name: String, dark: Boolean = false) {
    val busiest = PreviewExamples.compile(design).stages.maxBy { it.diagram?.elements?.size ?: 0 }
    stageInBuildTab(design, name, dark) { it.number == busiest.number }
  }

  private fun stageInBuildTab(
    design: BoardDesign,
    name: String,
    dark: Boolean = false,
    pick: (Stage) -> Boolean,
  ) {
    val compiled = PreviewExamples.compile(design)
    // The stage's diagram alone in its card, so the golden is about the drawing.
    val stage = compiled.stages.first(pick)
    val one =
      compiled.copy(stages = listOf(stage.copy(steps = emptyList(), callouts = emptyList())))
    runDesktopComposeUiTest(420, 600) {
      setContent {
        GrainCraftTheme(dark = dark) {
          Surface {
            InstantDiagrams { BuildTab(one, Modifier.width(RESULTS_PANE_WIDTH).fillMaxHeight()) }
          }
        }
      }
      waitForIdle()
      onAllNodes(isRoot())[0].captureRoboImage(
        "screenshots/diagram_${name}_build.png",
        screenshotOptions,
      )
    }
  }
}
