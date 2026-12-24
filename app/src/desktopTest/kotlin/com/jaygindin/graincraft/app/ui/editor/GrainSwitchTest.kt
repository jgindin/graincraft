package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.ui.library.startingPattern
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.woodIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 900

/** The design pane's three grains, and the confirmation a pattern the grain can't make needs. */
@OptIn(ExperimentalTestApi::class)
class GrainSwitchTest {
  @Test
  fun endToFaceWithCheckerboardAsksThenSwitchesToStripes() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.a) {
        onNodeWithTag("grain-face").performClick()
        awaitTag("grain-switch-confirm")
        val text = allText()
        assertTrue(text.contains("Switch to face grain?"), text)
        assertEquals("Switch to face grain", textOf("grain-switch-confirm"))
        // Nothing changes until it is confirmed.
        assertEquals(PreviewExamples.a, it.viewModel.state.value.design)
        onNodeWithTag("grain-switch-cancel").performClick()
        waitForIdle()
        assertEquals(PreviewExamples.a, it.viewModel.state.value.design)
        assertFalse(it.viewModel.state.value.canUndo)

        onNodeWithTag("grain-face").performClick()
        onNodeWithTag("grain-switch-confirm").performClick()
        waitForIdle()
        val design = it.viewModel.state.value.design
        assertEquals(GrainMode.FACE_GRAIN, design.grainMode)
        val stripes = assertIs<PatternSpec.Stripes>(design.pattern)
        assertEquals(setOf("black-walnut", "hard-maple"), stripes.woodIds().toSet())
        assertEquals("Stripes", textOf("pattern-card-name"))
      }
    }

  @Test
  fun faceToEdgeFromBookmatchSwitchesToStripesAndUndoes() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val bookmatch =
        PreviewExamples.a.copy(
          grainMode = GrainMode.FACE_GRAIN,
          finished = PreviewExamples.a.finished.copy(thickness = PreviewExamples.inch(0, 3, 4)),
          pattern = startingPattern(PatternKind.BOOKMATCH),
        )
      withEditor(bookmatch) {
        onNodeWithTag("grain-edge").performClick()
        awaitTag("grain-switch-confirm")
        assertTrue(allText().contains("Switch to edge grain?"))
        assertEquals("Switch to edge grain", textOf("grain-switch-confirm"))
        onNodeWithTag("grain-switch-confirm").performClick()
        waitForIdle()
        var design = it.viewModel.state.value.design
        assertEquals(GrainMode.EDGE_GRAIN, design.grainMode)
        val stripes = assertIs<PatternSpec.Stripes>(design.pattern)
        assertEquals(bookmatch.pattern.woodIds().toSet(), stripes.woodIds().toSet())

        // One undo brings back both the grain and the bookmatch.
        it.viewModel.undo()
        design = it.viewModel.state.value.design
        assertEquals(GrainMode.FACE_GRAIN, design.grainMode)
        assertEquals(bookmatch.pattern, design.pattern)
        assertFalse(it.viewModel.state.value.canUndo)
      }
    }

  @Test
  fun stripesSwitchBetweenAllThreeWithoutAsking() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) {
        val stripes = PreviewExamples.b.pattern
        listOf(
            "grain-face" to GrainMode.FACE_GRAIN,
            "grain-end" to GrainMode.END_GRAIN,
            "grain-edge" to GrainMode.EDGE_GRAIN,
          )
          .forEach { (tag, mode) ->
            onNodeWithTag(tag).performClick()
            waitForIdle()
            onNodeWithTag("grain-switch-confirm").assertDoesNotExist()
            assertEquals(mode, it.viewModel.state.value.design.grainMode)
            assertEquals(stripes, it.viewModel.state.value.design.pattern)
          }
      }
    }
}
