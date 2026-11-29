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
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 900
private const val W = "black-walnut"
private const val M = "hard-maple"

@OptIn(ExperimentalTestApi::class)
class BasketweaveParamsTest {
  private fun LiveEditor.weave(): PatternSpec.Basketweave =
    viewModel.state.value.design.pattern as PatternSpec.Basketweave

  /** The pieces the preview draws, from the latest compile. */
  private fun LiveEditor.pieceCount(): Int =
    (viewModel.state.value.compile as CompileResult.Ok).compiled.layout.pieces.size

  private fun ComposeUiTest.click(tag: String) = onNodeWithTag(tag).performScrollTo().performClick()

  @Test
  fun editingCellUpdatesPreviewAndLumber() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.f) { editor ->
        onNodeWithTag("tab-lumber").performClick()
        awaitTag("lumber-total")
        val lumber = textOf("lumber-total")
        val pieces = editor.pieceCount()

        onNodeWithTag("bw-cell").performScrollTo().performTextReplacement("2")
        awaitUntil { textOf("lumber-total") != lumber && editor.pieceCount() != pieces }
        assertEquals(inch(2), editor.weave().targetCell)
        assertNotEquals(lumber, textOf("lumber-total"))
        // Rows of 2" cells: fewer rows of larger cells, so fewer pieces on the board.
        val after = editor.pieceCount()
        assertTrue(after < pieces, "$pieces pieces became $after")
      }
    }

  @Test
  fun stripCountLimited2to5() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.f) { editor ->
        // Each new strip continues the alternation, up to five.
        repeat(2) { click("bw-add-strip") }
        awaitUntil { editor.weave().cellStrips.size == 5 }
        assertEquals(listOf(W, M, W, M, W), editor.weave().cellStrips)
        onNodeWithTag("bw-strip-4").performScrollTo().assertExists()
        onNodeWithTag("bw-add-strip").performScrollTo().assertIsNotEnabled()
        onNodeWithTag("bw-strip-5").assertDoesNotExist()

        // Down to two, the fewest a cell can have.
        repeat(3) { click("bw-remove-1") }
        awaitUntil { editor.weave().cellStrips.size == 2 }
        assertEquals(listOf(W, W), editor.weave().cellStrips)
        onNodeWithTag("bw-remove-0").performScrollTo().assertIsNotEnabled()
        onNodeWithTag("bw-remove-1").performScrollTo().assertIsNotEnabled()
        onNodeWithTag("bw-strip-2").assertDoesNotExist()
        onNodeWithTag("bw-add-strip").performScrollTo().assertIsEnabled()
      }
    }

  @Test
  fun pickingAStripsWoodChangesOnlyThatStrip() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.f) { editor ->
        click("bw-strip-2")
        click("bw-strip-2-american-cherry")
        awaitUntil { editor.weave().cellStrips.last() == "american-cherry" }
        assertEquals(
          listOf("black-walnut", "hard-maple", "american-cherry"),
          editor.weave().cellStrips,
        )
      }
    }
}
