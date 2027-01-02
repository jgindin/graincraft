package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.gindin.graincraft.app.ui.editor.editorShot
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test

/** The editor's Lumber and Build tabs over a rack the board can come from, in both themes. */
@OptIn(ExperimentalTestApi::class)
class LumberScreenshotTest {
  /** Example W: the walnut comes from two pieces, and the maple is to buy. */
  private fun plannedLumber(name: String, dark: Boolean) =
    editorShot(name, PreviewExamples.a, dark, pieces = PlanLumber.w) {
      onNodeWithTag("tab-lumber").performClick()
      showCuts(PlanLumber.wal14)
    }

  @Test fun plannedLumberLight() = plannedLumber("editor_a_lumber_plan_light", dark = false)

  @Test fun plannedLumberDark() = plannedLumber("editor_a_lumber_plan_dark", dark = true)

  /** The guide's milling table, which names the pieces. The editor opens on it. */
  private fun plannedBuild(name: String, dark: Boolean) =
    editorShot(name, PreviewExamples.a, dark, pieces = PlanLumber.w)

  @Test fun plannedBuildLight() = plannedBuild("editor_a_build_plan_light", dark = false)

  @Test fun plannedBuildDark() = plannedBuild("editor_a_build_plan_dark", dark = true)

  /** The search stays at the first piece, so the name can't change under the camera. */
  private fun checkingLumber(name: String, dark: Boolean) =
    editorShot(
      name,
      PreviewExamples.a,
      dark,
      pieces = PlanLumber.w,
      planner = HeldSearch().planner,
    ) {
      onNodeWithTag("tab-lumber").performClick()
    }

  @Test fun checkingLumberLight() = checkingLumber("editor_a_lumber_checking_light", dark = false)

  @Test fun checkingLumberDark() = checkingLumber("editor_a_lumber_checking_dark", dark = true)
}
