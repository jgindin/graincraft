package com.gindin.graincraft.app.ui.lumber

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.diagram.LocalDiagramDispatcher
import com.gindin.graincraft.app.ui.editor.LumberTab
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.editor.withEditor
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewHost
import com.gindin.graincraft.core.stock.RemovalReason
import kotlin.test.Test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler

/** A planned piece's row opens to how to cut it. */
@OptIn(ExperimentalTestApi::class)
class FromYourLumberTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)

  @Test
  fun aPieceOpensToItsCutsAndCloses() =
    lumberTab(a, PlanLumber.w) {
      val row = onNodeWithTag("plan-piece-wal14")
      row.assertContentDescriptionEquals("Show cuts").performClick()
      row.assertContentDescriptionEquals("Hide cuts")
      onNodeWithTag("diagram-canvas").assertExists()
      for (text in
        listOf(
          "Crosscut 23\" from the end without the label.",
          "Joint one edge, and plane to 1-9/16\".",
          "Rip 3 strips 1-1/2\" wide.",
          "3.",
          """Leaves 8/4 × 6-1/4" × 26-7/8", and 1-9/16" × 1-1/8" × 23"""",
        )) {
        onNodeWithText(text).assertExists()
      }
      onNodeWithTag("plan-cuts-wal9").assertDoesNotExist()

      row.performClick()
      onNodeWithTag("plan-cuts-wal14").assertDoesNotExist()
    }

  @Test
  fun theCutsAreWorkedOutOffTheMainThread() =
    runDesktopComposeUiTest(1600, 1200) {
      val scheduler = TestCoroutineScheduler()
      val lumber = lumberFor(a, storeWith(PlanLumber.w))
      setContent {
        val open = remember { mutableStateOf(emptySet<String>()) }
        PreviewHost {
          CompositionLocalProvider(
            LocalDiagramDispatcher provides StandardTestDispatcher(scheduler),
          ) {
            LumberTab(a, PreviewExamples.woods, lumber, open, Modifier.fillMaxSize())
          }
        }
      }
      onNodeWithTag("plan-piece-wal14").performClick()
      onNodeWithTag("plan-cuts-wal14").assertDoesNotExist()

      scheduler.runCurrent()
      waitForIdle()
      onNodeWithTag("plan-cuts-wal14").assertExists()
    }

  @Test
  fun anOpenPieceStaysOpenThroughANewPlanAndADesignWithErrors() =
    runDesktopComposeUiTest(1400, 900) {
      withEditor(PreviewExamples.a, pieces = PlanLumber.w) { editor ->
        onNodeWithTag("tab-lumber").performClick()
        onNodeWithTag("plan-piece-wal14").performClick()
        onNodeWithText("Rip 3 strips 1-1/2\" wide.").assertExists()

        editor.rack.update { it.remove("wal9", RemovalReason.USED, "", 42L) }
        awaitText("Section 2: Crosscut 23\" from the end without the label.")

        editor.viewModel.edit { it.copy(finished = it.finished.copy(length = inch(0))) }
        awaitText("Fix the errors in the design to see its lumber.")
        editor.viewModel.undo()
        awaitTag("plan-cuts-wal14")
      }
    }

  private fun ComposeUiTest.awaitText(text: String) = awaitUntil {
    onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
  }
}
