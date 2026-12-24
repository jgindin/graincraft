package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.kind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 900

/** The pattern card in the design pane and the dialog that changes the pattern. */
@OptIn(ExperimentalTestApi::class)
class PatternPickerTest {
  @Test
  fun cardShowsCurrentPattern() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.a) {
        onNodeWithTag("pattern-card").assertExists()
        assertEquals("Checkerboard", textOf("pattern-card-name"))
        onNodeWithTag("pattern-change").assertExists()
      }
      withEditor(PreviewExamples.b) { assertEquals("Stripes", textOf("pattern-card-name")) }
    }

  @Test
  fun dialogListsKindsGroupedByGrain() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.a) {
        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        val text = allText()
        assertTrue(text.contains("Any grain"), text)
        assertTrue(text.contains("End grain only"), text)
        assertTrue(text.contains("Parallel strips along the board"), text)
        assertTrue(text.contains("Alternating squares"), text)
        assertTrue(text.contains("Offset bricks with mortar lines"), text)
        PatternKind.entries.forEach {
          onNodeWithTag("pattern-option-${it.name.lowercase()}").assertExists()
        }
        onNodeWithTag("pattern-option-checkerboard").assertIsSelected()
        onNodeWithTag("pattern-cancel").performClick()
        onNodeWithTag("pattern-dialog").assertDoesNotExist()
      }
    }

  @Test
  fun endGrainKindsDisabledInEdgeGrainWithReason() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) {
        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        val text = allText()
        assertTrue(
          text.contains(
            "End grain only: an edge-grain checkerboard needs end-to-end glue joints, which fail",
          ),
          text,
        )
        assertTrue(
          text.contains(
            "End grain only: an edge-grain brick needs end-to-end glue joints, which fail",
          ),
          text,
        )
      }
      // In end grain nothing is held back.
      withEditor(PreviewExamples.a) {
        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        assertFalse(allText().contains("needs end-to-end glue joints"))
      }
    }

  @Test
  fun choosingEndGrainKindInEdgeGrainAsksToSwitch() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) {
        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        onNodeWithTag("pattern-option-brick").performClick()
        onNodeWithTag("pattern-choose").performClick()
        awaitTag("grain-switch-confirm")
        // Nothing has changed yet, and cancelling keeps it so.
        assertEquals(GrainMode.EDGE_GRAIN, it.viewModel.state.value.design.grainMode)
        onNodeWithTag("grain-switch-cancel").performClick()
        waitForIdle()
        var design = it.viewModel.state.value.design
        assertEquals(GrainMode.EDGE_GRAIN, design.grainMode)
        assertEquals(PatternKind.STRIPES, design.pattern.kind)
        assertFalse(it.viewModel.state.value.canUndo)

        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        onNodeWithTag("pattern-option-brick").performClick()
        onNodeWithTag("pattern-choose").performClick()
        awaitTag("grain-switch-confirm")
        onNodeWithTag("grain-switch-confirm").performClick()
        waitForIdle()
        design = it.viewModel.state.value.design
        assertEquals(GrainMode.END_GRAIN, design.grainMode)
        assertTrue(design.pattern is PatternSpec.Brick)

        // Grain and pattern came back with a single undo.
        it.viewModel.undo()
        design = it.viewModel.state.value.design
        assertEquals(GrainMode.EDGE_GRAIN, design.grainMode)
        assertEquals(PatternKind.STRIPES, design.pattern.kind)
        assertFalse(it.viewModel.state.value.canUndo)
      }
    }

  @Test
  fun woodsCarryOverAndOneUndoStep() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.a) {
        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        onNodeWithTag("pattern-option-brick").performClick()
        onNodeWithTag("pattern-choose").performClick()
        waitForIdle()
        onNodeWithTag("pattern-dialog").assertDoesNotExist()
        val brick = it.viewModel.state.value.design.pattern as PatternSpec.Brick
        assertEquals("black-walnut", brick.brickSpecies)
        assertEquals("hard-maple", brick.mortarSpecies)
        assertEquals("Brick", textOf("pattern-card-name"))

        it.viewModel.undo()
        assertEquals(PreviewExamples.a.pattern, it.viewModel.state.value.design.pattern)
        assertFalse(it.viewModel.state.value.canUndo)
      }
    }

  @Test
  fun thumbnailsAppearWhenCompiled() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.a) {
        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        // The cards merge their contents, so the boards are looked up in the unmerged tree. Example
        // A's 12" width halves to more than the bandsaw resaws, so its bookmatch card says so.
        PatternKind.entries.forEach { kind ->
          val shown = if (kind == PatternKind.BOOKMATCH) "pattern-error" else "pattern-thumbnail"
          val tag = "$shown-${kind.tagName}"
          awaitUntil {
            onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
          }
        }
      }
    }

  @Test
  fun kindThatCannotBeBuiltShowsItsMessage() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(UNEVEN_DESIGN) {
        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        val error = "pattern-error-stripes"
        awaitUntil {
          onAllNodesWithTag(error, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val shown =
          onNodeWithTag(error, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString("") { t -> t.text }
        assertEquals(deepCutMessage("3-5/8\""), shown)
        // The kind that builds still shows its board.
        awaitUntil {
          onAllNodesWithTag("pattern-thumbnail-checkerboard", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()
        }
      }
    }
}
