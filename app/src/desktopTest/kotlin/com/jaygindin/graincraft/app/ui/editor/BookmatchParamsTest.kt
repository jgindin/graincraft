package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.enterText
import com.jaygindin.graincraft.app.testutil.typeText
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 1000
private const val RANGE_ERROR = "The seam width must be between"

private fun LiveEditor.bookmatch(): PatternSpec.Bookmatch =
  viewModel.state.value.design.pattern as PatternSpec.Bookmatch

/** The woods the preview draws, from the latest compile. */
private fun LiveEditor.drawnWoods(): Set<String> =
  (viewModel.state.value.compile as CompileResult.Ok)
    .compiled
    .layout
    .pieces
    .map { it.speciesId }
    .toSet()

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.pick(tag: String, wood: String) {
  onNodeWithTag(tag).performScrollTo().performClick()
  onNodeWithTag("$tag-$wood").performClick()
  waitForIdle()
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.enterWidth(text: String) {
  onNodeWithTag("bm-seam-width").performScrollTo().enterText(text)
  waitForIdle()
}

/** A bookmatch's fields: the wood, and the seam strip with its wood and width. */
@OptIn(ExperimentalTestApi::class)
class BookmatchParamsTest {
  private val seamed = PreviewExamples.faceH
  private val unseamed = seamed.copy(pattern = PatternSpec.Bookmatch("black-walnut"))

  private fun edit(design: BoardDesign, block: ComposeUiTest.(LiveEditor) -> Unit) =
    runDesktopComposeUiTest(WIDE, TALL) { withEditor(design, block = block) }

  @Test
  fun seamSwitchAddsAndRemovesSeam() =
    edit(unseamed) { editor ->
      onNodeWithTag("bm-seam-wood").assertDoesNotExist()
      onNodeWithTag("bm-seam-width").assertDoesNotExist()
      onNodeWithTag("bm-seam").performScrollTo().performClick()
      waitForIdle()
      val seam = Strip("hard-maple", inch(0, 1, 4))
      assertEquals(seam, editor.bookmatch().seam)
      onNodeWithTag("bm-seam-wood").assertExists()
      onNodeWithTag("bm-seam-width").assertExists()
      onNodeWithTag("bm-seam").performScrollTo().performClick()
      waitForIdle()
      assertNull(editor.bookmatch().seam)
      onNodeWithTag("bm-seam-wood").assertDoesNotExist()

      // Each switch is its own undo step.
      editor.viewModel.undo()
      assertEquals(seam, editor.bookmatch().seam)
      editor.viewModel.undo()
      assertNull(editor.bookmatch().seam)
      assertFalse(editor.viewModel.state.value.canUndo)
    }

  @Test
  fun newSeamContrastsWithAMapleBoard() =
    edit(seamed.copy(pattern = PatternSpec.Bookmatch("hard-maple"))) { editor ->
      onNodeWithTag("bm-seam").performScrollTo().performClick()
      waitForIdle()
      assertEquals("black-walnut", editor.bookmatch().seam?.speciesId)
    }

  @Test
  fun seamWidthClampsToRange() =
    edit(seamed) { editor ->
      enterWidth("2")
      assertTrue(allText().contains(RANGE_ERROR), allText())
      assertEquals(inch(0, 1, 4), editor.bookmatch().seam?.width)
      enterWidth("1/2")
      assertFalse(allText().contains(RANGE_ERROR), allText())
      assertEquals(inch(0, 1, 2), editor.bookmatch().seam?.width)
      enterWidth("1/16")
      assertTrue(allText().contains(RANGE_ERROR), allText())
      assertEquals(inch(0, 1, 2), editor.bookmatch().seam?.width)
      // The two ends of the range are both allowed.
      enterWidth("1/8")
      assertEquals(inch(0, 1, 8), editor.bookmatch().seam?.width)
      enterWidth("1")
      assertEquals(inch(1), editor.bookmatch().seam?.width)
    }

  @Test
  fun eachSeamWidthEnteredIsOneUndoStep() =
    edit(seamed) { editor ->
      enterWidth("1/2")
      enterWidth("3/4")
      editor.viewModel.undo()
      assertEquals(inch(0, 1, 2), editor.bookmatch().seam?.width)
      editor.viewModel.undo()
      assertEquals(seamed.pattern, editor.viewModel.state.value.design.pattern)
      assertFalse(editor.viewModel.state.value.canUndo)
    }

  @Test
  fun aSeamWidthOutOfRangeSaysSoWhileItIsTyped() =
    edit(seamed) { editor ->
      onNodeWithTag("bm-seam-width").performScrollTo().typeText("1")
      waitForIdle()
      // 1" is in range, but it can be the start of 1/2.
      assertEquals(inch(0, 1, 4), editor.bookmatch().seam?.width)
      onNodeWithTag("bm-seam-width").typeText("12")
      waitForIdle()
      assertTrue(allText().contains(RANGE_ERROR), allText())

      onNodeWithTag("dim-width").requestFocus()
      waitForIdle()
      assertFalse(allText().contains(RANGE_ERROR), allText())
      assertEquals(seamed.pattern, editor.bookmatch())
    }

  @Test
  fun savedSeamOutOfRangeShowsWhy() =
    edit(
      seamed.copy(
        pattern = PatternSpec.Bookmatch("black-walnut", Strip("hard-maple", inch(2))),
      ),
    ) {
      // Under the field as well as in the preview's error, so the field's own texts are read.
      val field = onNodeWithTag("bm-seam-width").performScrollTo().fetchSemanticsNode()
      val texts =
        field.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
      assertTrue(texts.contains(RANGE_ERROR), texts)
    }

  @Test
  fun woodChangeUpdatesPreview() =
    edit(seamed) { editor ->
      assertEquals(setOf("black-walnut", "hard-maple"), editor.drawnWoods())
      pick("bm-wood", "american-cherry")
      awaitUntil { editor.drawnWoods() == setOf("american-cherry", "hard-maple") }
      assertEquals("american-cherry", editor.bookmatch().speciesId)
      pick("bm-seam-wood", "black-walnut")
      awaitUntil { editor.drawnWoods() == setOf("american-cherry", "black-walnut") }
      assertEquals(Strip("black-walnut", inch(0, 1, 4)), editor.bookmatch().seam)
    }

  @Test
  fun offersWoodSuggestions() =
    edit(seamed) { onNodeWithTag("suggest-woods").performScrollTo().assertExists() }
}
