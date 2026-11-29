package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.palette.toLab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 1000

/** The tumbling cubes pattern's fields: three woods and the cube edge. */
@OptIn(ExperimentalTestApi::class)
class CubesParamsTest {
  private fun LiveEditor.cubes(): PatternSpec.TumblingCubes =
    viewModel.state.value.design.pattern as PatternSpec.TumblingCubes

  /** The pieces the preview draws, from the latest compile. */
  private fun LiveEditor.pieceCount(): Int =
    (viewModel.state.value.compile as CompileResult.Ok).compiled.layout.pieces.size

  @Test
  fun editingEdgeUpdatesPreview() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.d) { editor ->
        val pieces = editor.pieceCount()
        onNodeWithTag("cubes-edge").performScrollTo().performTextReplacement("1/2")
        awaitUntil { editor.cubes().targetEdge == inch(0, 1, 2) && editor.pieceCount() != pieces }
        // Smaller cubes: more pieces on the board.
        assertTrue(editor.pieceCount() > pieces, "$pieces pieces became ${editor.pieceCount()}")
      }
    }

  @Test
  fun pickingAWoodChangesOnlyThatRole() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.d) { editor ->
        onNodeWithTag("cubes-left").performScrollTo().performClick()
        onNodeWithTag("cubes-left-hard-maple").performClick()
        awaitUntil { editor.cubes().left == "hard-maple" }
        assertEquals("hard-maple", editor.cubes().top)
        assertEquals("american-cherry", editor.cubes().right)
        onNodeWithTag("cubes-top").performScrollTo().performClick()
        onNodeWithTag("cubes-top-black-walnut").performClick()
        awaitUntil { editor.cubes().top == "black-walnut" }
        onNodeWithTag("cubes-right").performScrollTo().performClick()
        onNodeWithTag("cubes-right-black-walnut").performClick()
        awaitUntil { editor.cubes().right == "black-walnut" }
      }
    }

  private fun ComposeUiTest.openSuggestions() {
    onNodeWithTag("suggest-woods").performScrollTo().performClick()
    awaitTag("suggest-dialog")
    awaitTag("suggest-card-1")
  }

  @Test
  fun suggestKeepsLightToDarkOrder() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.d) { editor ->
        repeat(2) { card ->
          openSuggestions()
          onNodeWithTag("suggest-card-$card").performClick()
          onNodeWithTag("suggest-apply").performClick()
          waitForIdle()
          val woods = editor.viewModel.state.value.woods
          val (top, left, right) =
            with(editor.cubes()) { listOf(top, left, right) }
              .map { woods.byId(it)!!.oiled.base.toLab().l }
          assertTrue(top > left && left > right, "L* $top, $left, $right is not light to dark")
        }
      }
    }
}
