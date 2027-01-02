@file:OptIn(ExperimentalTestApi::class)

package com.gindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.design.withWoods
import com.gindin.graincraft.core.design.woodIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 1000
private const val PAGE = 4

private fun ComposeUiTest.open() {
  onNodeWithTag("suggest-woods").performScrollTo().performClick()
  awaitTag("suggest-dialog")
  awaitCards(PAGE)
}

private fun ComposeUiTest.awaitCards(count: Int) = awaitTag("suggest-card-${count - 1}")

private fun ComposeUiTest.cardTexts(count: Int) = List(count) { textOf("suggest-card-$it") }

private fun ComposeUiTest.has(tag: String) =
  onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

/** The "Suggest woods" button under the wood fields and its dialog. */
class SuggestWoodsDialogTest {
  @Test
  fun opensWithCurrentWoods() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) {
        open()
        assertEquals("Black Walnut", textOf("suggest-current-0"))
        assertEquals("Hard Maple", textOf("suggest-current-1"))
        assertEquals("Black Cherry", textOf("suggest-current-2"))
        assertEquals(PAGE, (0 until PAGE * 2).count { has("suggest-card-$it") })
      }
    }

  @Test
  fun pinKeepsWood() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) {
        open()
        val unpinned = cardTexts(PAGE)
        onNodeWithTag("suggest-pin-0").performClick()
        awaitCards(PAGE)
        val pinned = cardTexts(PAGE)
        assertNotEquals(unpinned, pinned)
        assertTrue(pinned.all { it.contains("Black Walnut") }, pinned.toString())
      }
    }

  @Test
  fun moreShowsNextPage() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) {
        open()
        assertTrue(!has("suggest-card-$PAGE"))
        val first = cardTexts(PAGE)
        onNodeWithTag("suggest-more").performScrollTo().performClick()
        awaitCards(PAGE * 2)
        val all = cardTexts(PAGE * 2)
        assertEquals(first, all.take(PAGE))
        assertEquals(PAGE * 2, all.distinct().size)
      }
    }

  @Test
  fun applyIsOneUndoStep() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) { editor ->
        val original = editor.viewModel.state.value.design
        open()
        val second = textOf("suggest-card-1")
        onNodeWithTag("suggest-card-1").performClick()
        onNodeWithTag("suggest-apply").assertIsEnabled().performClick()
        waitForIdle()
        val applied = editor.viewModel.state.value.design
        val ids = applied.pattern.woodIds()
        assertNotEquals(original.pattern.woodIds(), ids)
        val names = ids.map { editor.viewModel.state.value.woods.byId(it)!!.name }
        names.forEach { assertTrue(second.contains(it), "$it in $second") }
        assertTrue(!has("suggest-dialog"))

        editor.viewModel.undo()
        assertEquals(original.pattern, editor.viewModel.state.value.design.pattern)
        assertTrue(!editor.viewModel.state.value.canUndo)
      }
    }

  @Test
  fun cautionSwitchChangesResults() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) {
        open()
        val without = cardTexts(PAGE)
        onNodeWithTag("suggest-caution").performClick()
        awaitCards(PAGE)
        assertNotEquals(without, cardTexts(PAGE))
      }
    }

  @Test
  fun lowContrastChipShown() =
    runDesktopComposeUiTest(WIDE, TALL) {
      // Two pale woods that both stay: no pair reaches the contrast floor.
      val pale = PreviewExamples.a.copy(pattern = PreviewExamples.a.pattern.withWoods(PALE))
      withEditor(pale) {
        open()
        onNodeWithTag("suggest-pin-0").performClick()
        onNodeWithTag("suggest-pin-1").performClick()
        awaitTag("suggest-card-0")
        assertTrue(has("suggest-low-contrast-0"))
      }
      withEditor(PreviewExamples.b) {
        open()
        assertTrue((0 until PAGE).none { has("suggest-low-contrast-$it") })
      }
    }

  @Test
  fun pinsThatLeaveNoFittingWoodShowAMessage() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) { editor ->
        editor.viewModel.applyWoods(listOf("bloodwood", "eastern-white-pine", "black-walnut"))
        // The previous woods' compile stays until the new one lands, and the button is disabled
        // until then, so wait until the screen has these woods and their board.
        awaitUntil {
          "Bloodwood" in allText() &&
            onAllNodes(hasTestTag("suggest-woods") and isEnabled())
              .fetchSemanticsNodes()
              .isNotEmpty()
        }
        open()
        onNodeWithTag("suggest-pin-0").performClick()
        onNodeWithTag("suggest-pin-1").performClick()
        awaitTag("suggest-empty")
        assertEquals("No wood fits the woods you pinned — unpin one", textOf("suggest-empty"))
        assertTrue(!has("suggest-card-0"))
        onNodeWithTag("suggest-apply").assertIsNotEnabled()
        onNodeWithTag("suggest-pin-1").performClick()
        awaitTag("suggest-card-0")
        assertTrue(!has("suggest-empty"))
      }
    }

  @Test
  fun previewsAreCompiledPerCard() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) {
        open()
        repeat(PAGE) { i ->
          awaitUntil {
            onAllNodesWithTag("suggest-preview-$i", useUnmergedTree = true)
              .fetchSemanticsNodes()
              .isNotEmpty()
          }
        }
        repeat(PAGE) {
          assertTrue(
            onAllNodesWithTag("suggest-spinner-$it", useUnmergedTree = true)
              .fetchSemanticsNodes()
              .isEmpty(),
          )
        }
      }
    }

  @Test
  fun buttonIsDisabledWhenTheDesignDoesNotCompile() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val broken =
        PreviewExamples.b.copy(
          pattern = PatternSpec.Stripes(listOf(Strip("no-such-wood", PreviewExamples.inch(1)))),
        )
      withEditor(broken) {
        awaitTag("suggest-woods")
        onNodeWithTag("suggest-woods").assertIsNotEnabled()
      }
      withEditor(PreviewExamples.b) { onNodeWithTag("suggest-woods").assertIsEnabled() }
    }

  @Test
  fun everyPatternHasTheButton() =
    runDesktopComposeUiTest(WIDE, TALL) {
      listOf(PreviewExamples.a, PreviewExamples.b, PreviewExamples.c).forEach { design: BoardDesign
        ->
        withEditor(design) { assertTrue(has("suggest-woods")) }
      }
    }

  private companion object {
    val PALE = listOf("hard-maple", "white-ash")
  }
}

/** Roles that hold the same wood: the dialog still opens, pins and applies. */
class SuggestWoodsRepeatedWoodTest {
  @Test
  fun sameWoodInTwoRolesOpensAndPins() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val maple = PreviewExamples.a.copy(pattern = PreviewExamples.a.pattern.withWoods(SAME))
      val brick = PreviewExamples.c.copy(pattern = PreviewExamples.c.pattern.withWoods(SAME))
      listOf(maple, brick).forEach { design ->
        withEditor(design) {
          open()
          assertEquals("Hard Maple", textOf("suggest-current-0"))
          assertEquals("Hard Maple", textOf("suggest-current-1"))
          onNodeWithTag("suggest-pin-0").performClick()
          onNodeWithTag("suggest-pin-1").performClick()
          awaitUntil { has("suggest-card-0") || has("suggest-empty") }
        }
      }
    }

  @Test
  fun repeatedWoodAppliedToStripesCompilesAndReopens() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.b) { editor ->
        editor.viewModel.applyWoods(listOf("black-walnut", "hard-maple", "black-walnut"))
        awaitUntil {
          (editor.viewModel.state.value.compile as? CompileResult.Ok)?.compiled?.design?.pattern ==
            editor.viewModel.state.value.design.pattern
        }
        waitForIdle()
        open()
        assertEquals("Black Walnut", textOf("suggest-current-0"))
        assertEquals("Hard Maple", textOf("suggest-current-1"))
        onNodeWithTag("suggest-pin-1").performClick()
        awaitTag("suggest-card-0")
      }
    }

  private companion object {
    val SAME = listOf("hard-maple", "hard-maple")
  }
}
