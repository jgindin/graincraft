package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val WIDE = 1400
private const val TALL = 900
private const val EXAMPLE_H_SEED = 42L

/** The chaotic pattern's fields and Reshuffle. */
@OptIn(ExperimentalTestApi::class)
class ChaoticParamsTest {
  private fun ComposeUiTest.click(tag: String) = onNodeWithTag(tag).performScrollTo().performClick()

  @Test
  fun reshuffleChangesSeedAndIsUndoable() = runTest {
    val vm = editor(PreviewExamples.h)
    vm.reshuffle()
    val first = vm.chaos().seed
    assertNotEquals(EXAMPLE_H_SEED, first)
    // Only the seed changed, and it is one undo step.
    assertEquals(PreviewExamples.h.pattern, vm.chaos().copy(seed = EXAMPLE_H_SEED))
    // Virtual time has not moved, yet a second reshuffle still gives another seed.
    vm.reshuffle()
    assertNotEquals(first, vm.chaos().seed)
    vm.undo()
    assertEquals(first, vm.chaos().seed)
    vm.undo()
    assertEquals(EXAMPLE_H_SEED, vm.chaos().seed)
    assertTrue(!vm.state.value.canUndo)
    // A later time gives a different seed again.
    advance(1)
    vm.reshuffle()
    assertNotEquals(first, vm.chaos().seed)
  }

  @Test
  fun reshufflingAnotherPatternDoesNothing() = runTest {
    val vm = editor(PreviewExamples.f)
    vm.reshuffle()
    assertTrue(!vm.state.value.canUndo)
  }

  @Test
  fun minAboveMaxShowsError() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.h) { editor ->
        onNodeWithTag("chaos-min").performScrollTo().performTextReplacement("2")
        awaitUntil {
          editor.viewModel.state.value.compile is CompileResult.Failed &&
            allText().contains("must be no more than the maximum")
        }
        assertEquals(inch(2), editor.viewModel.chaos().minWidth)
        assertContains(allText(), "The minimum strip width (2\") must be no more than")
      }
    }

  @Test
  fun editingWidthsShiftAndRowUpdatesThePattern() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.h) { editor ->
        onNodeWithTag("chaos-max").performScrollTo().performTextReplacement("1")
        onNodeWithTag("chaos-shift").performScrollTo().performTextReplacement("1/2")
        onNodeWithTag("chaos-row").performScrollTo().performTextReplacement("2")
        awaitUntil { editor.viewModel.chaos().rowHeight == inch(2) }
        assertEquals(inch(1), editor.viewModel.chaos().maxWidth)
        assertEquals(inch(0, 1, 2), editor.viewModel.chaos().maxShift)
      }
    }

  @Test
  fun reshuffleButtonChangesTheSeed() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.h) { editor ->
        click("chaos-reshuffle")
        awaitUntil { editor.viewModel.chaos().seed != EXAMPLE_H_SEED }
      }
    }

  @Test
  fun speciesCountLimited2to4() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.h) { editor ->
        click("chaos-add-species")
        awaitUntil { editor.viewModel.chaos().species.size == 4 }
        onNodeWithTag("chaos-add-species").performScrollTo().assertIsNotEnabled()
        onNodeWithTag("chaos-species-3").performScrollTo().assertExists()

        repeat(2) { click("chaos-remove-0") }
        awaitUntil { editor.viewModel.chaos().species.size == 2 }
        onNodeWithTag("chaos-remove-0").performScrollTo().assertIsNotEnabled()
        onNodeWithTag("chaos-add-species").performScrollTo().assertIsEnabled()
        onNodeWithTag("chaos-species-2").assertDoesNotExist()
      }
    }

  @Test
  fun pickingASpeciesChangesOnlyThatOne() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.h) { editor ->
        click("chaos-species-1")
        click("chaos-species-1-american-cherry")
        awaitUntil { editor.viewModel.chaos().species[1] == "american-cherry" }
        assertEquals(
          listOf("black-walnut", "american-cherry", "american-cherry"),
          editor.viewModel.chaos().species,
        )
      }
    }
}

private fun EditorViewModel.chaos(): PatternSpec.Chaotic =
  state.value.design.pattern as PatternSpec.Chaotic
