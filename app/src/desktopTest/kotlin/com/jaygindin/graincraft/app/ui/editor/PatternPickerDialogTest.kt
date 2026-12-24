package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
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
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 900

/** The picker's groups by the grains a pattern allows, and choosing a face-grain-only pattern. */
@OptIn(ExperimentalTestApi::class)
class PatternPickerDialogTest {
  @Test
  fun groupsByGrain() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.a) {
        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        val text = allText()
        assertTrue(text.contains("Any grain"), text)
        assertTrue(text.contains("Face grain only"), text)
        assertTrue(text.contains("End grain only"), text)
        val groups = listOf("any", "face", "end")
        PatternKind.entries.forEach { kind ->
          val expected =
            when (kind) {
              PatternKind.STRIPES -> "any"
              PatternKind.BOOKMATCH -> "face"
              else -> "end"
            }
          groups.forEach { group ->
            val inGroup =
              onAllNodes(
                  hasTestTag("pattern-option-${kind.tagName}") and
                    hasAnyAncestor(hasTestTag("pattern-group-$group")),
                )
                .fetchSemanticsNodes()
                .isNotEmpty()
            assertEquals(group == expected, inGroup, "$kind in $group")
          }
        }
      }
    }

  /** A kind whose grains match no group would be left out of the picker without a word. */
  @Test
  fun everyKindIsInExactlyOneGroup() {
    PatternKind.entries.forEach { kind ->
      assertEquals(1, PICKER_GROUPS.count { it.holds(kind) }, "$kind")
    }
  }

  @Test
  fun choosingBookmatchOnEndGrainAsksToSwitchToFace() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.a) {
        onNodeWithTag("pattern-change").performClick()
        awaitTag("pattern-dialog")
        assertTrue(allText().contains("Face grain only: a bookmatch"))
        onNodeWithTag("pattern-option-bookmatch").performClick()
        onNodeWithTag("pattern-choose").performClick()
        awaitTag("grain-switch-confirm")
        assertTrue(allText().contains("Switch to face grain?"))
        assertEquals("Switch to face grain", textOf("grain-switch-confirm"))
        assertEquals(PreviewExamples.a, it.viewModel.state.value.design)

        onNodeWithTag("grain-switch-confirm").performClick()
        waitForIdle()
        var design = it.viewModel.state.value.design
        assertEquals(GrainMode.FACE_GRAIN, design.grainMode)
        assertIs<PatternSpec.Bookmatch>(design.pattern)

        it.viewModel.undo()
        design = it.viewModel.state.value.design
        assertEquals(GrainMode.END_GRAIN, design.grainMode)
        assertEquals(PatternKind.CHECKERBOARD, design.pattern.kind)
        assertFalse(it.viewModel.state.value.canUndo)
      }
    }
}
