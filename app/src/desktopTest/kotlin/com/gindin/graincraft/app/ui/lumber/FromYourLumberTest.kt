package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.editor.withEditor
import com.gindin.graincraft.app.ui.preview.PreviewExamples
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
      setContent { LumberTabHost(a, lumber, StandardTestDispatcher(scheduler)) }
      onNodeWithTag("plan-piece-wal14").performClick()
      onNodeWithTag("plan-cuts-wal14").assertDoesNotExist()

      scheduler.runCurrent()
      waitForIdle()
      onNodeWithTag("plan-cuts-wal14").assertExists()
    }

  /** Steps for a plan that has gone would spoil the piece. */
  @Test
  fun aNewPlanNeverShowsTheLastPlansCuts() =
    runDesktopComposeUiTest(1600, 1200) {
      val scheduler = TestCoroutineScheduler()
      var lumber by mutableStateOf(lumberFor(a, storeWith(PlanLumber.w)))
      val dispatcher = StandardTestDispatcher(scheduler)
      setContent { LumberTabHost(a, lumber, dispatcher) }
      onNodeWithTag("plan-piece-wal14").performClick()
      waitForIdle()
      scheduler.runCurrent()
      onNodeWithText("Rip 3 strips 1-1/2\" wide.").assertExists()

      lumber = lumberFor(a, storeWith(listOf(PlanLumber.wal14)))
      onNodeWithTag("plan-piece-wal14").assertTextContains("4 strips", substring = true)
      onNodeWithTag("plan-cuts-wal14").assertDoesNotExist()

      scheduler.runCurrent()
      onNodeWithText("Section 2: Crosscut 23\" from the end without the label.").assertExists()
    }

  @Test
  fun aNewPlanThatLeavesAPieceAsItWasKeepsItsCuts() =
    runDesktopComposeUiTest(1600, 1200) {
      val scheduler = TestCoroutineScheduler()
      var lumber by mutableStateOf(lumberFor(a, storeWith(PlanLumber.w)))
      val dispatcher = StandardTestDispatcher(scheduler)
      setContent { LumberTabHost(a, lumber, dispatcher) }
      onNodeWithTag("plan-piece-wal14").performClick()
      waitForIdle()
      scheduler.runCurrent()
      onNodeWithTag("plan-cuts-wal14").assertExists()

      lumber = lumberFor(a, storeWith(PlanLumber.w + PlanLumber.map2))
      onNodeWithTag("plan-piece-map2").assertExists()
      onNodeWithTag("plan-cuts-wal14").assertExists()
    }

  @Test
  fun theWholeOfALongPieceShows() =
    runDesktopComposeUiTest(1400, 900) {
      withEditor(PreviewExamples.a, pieces = PlanLumber.w) {
        onNodeWithTag("tab-lumber").performClick()
        onNodeWithTag("plan-piece-wal14").performClick()
        onNodeWithTag("diagram-canvas").assertExists()
        onNodeWithTag("diagram-scrollbar").assertDoesNotExist()
      }
    }

  @Test
  fun anOpenPieceStaysOpenWhileANarrowWindowShowsThePreview() =
    runDesktopComposeUiTest(1100, 800) {
      withEditor(PreviewExamples.a, pieces = PlanLumber.w) {
        onNodeWithTag("tab-lumber").performClick()
        onNodeWithTag("plan-piece-wal14").performClick()
        onNodeWithTag("tab-preview").performClick()
        onNodeWithTag("plan-cuts-wal14").assertDoesNotExist()
        onNodeWithTag("tab-lumber").performClick()
        onNodeWithTag("plan-cuts-wal14").assertExists()
      }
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
