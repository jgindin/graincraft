package com.gindin.graincraft.app.ui.components

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.gindin.graincraft.app.App
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.withEditor
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test

/** Clicking the words of a switch turns it, on every screen that has one. */
@OptIn(ExperimentalTestApi::class)
class LabelledSwitchTest {
  /** Clicks the words [label], not the switch, and then the switch's end of its row. */
  private fun ComposeUiTest.assertWordsToggle(tag: String, label: String) {
    val row = onNodeWithTag(tag).performScrollTo()
    val before = row.fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
    val on = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, before)
    row.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
    val words = onNode(hasText(label) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)
    words.performClick()
    waitForIdle()
    onNodeWithTag(tag).assert(!on)
    words.performClick()
    waitForIdle()
    onNodeWithTag(tag).assert(on)
  }

  @Test
  fun theWordsOfBothSwitchesInSuggestWoods() =
    runDesktopComposeUiTest(1400, 1000) {
      withEditor(PreviewExamples.a, pieces = PlanLumber.w) {
        onNodeWithTag("suggest-woods").performScrollTo().performClick()
        awaitTag("suggest-card-0")
        assertWordsToggle("suggest-owned", "Only woods I have")
        assertWordsToggle("suggest-caution", "Include Caution woods")
      }
    }

  /** The switch is at the left end of its row, where the words are not. */
  @Test
  fun theSwitchItselfStillTurns() =
    runDesktopComposeUiTest(1400, 1000) {
      withEditor(PreviewExamples.a, pieces = PlanLumber.w) {
        onNodeWithTag("suggest-woods").performScrollTo().performClick()
        awaitTag("suggest-card-0")
        val row = onNodeWithTag("suggest-owned").assertIsOff()
        row.performTouchInput { click(centerLeft.copy(x = 20f)) }
        waitForIdle()
        row.assertIsOn()
      }
    }

  @Test
  fun theWordsOfTheEdgeDetailSwitches() =
    runDesktopComposeUiTest(1400, 1000) {
      withEditor(PreviewExamples.a) {
        assertWordsToggle("edge-groove", "Juice groove")
        assertWordsToggle("edge-grips", "Finger grips at both ends")
        assertWordsToggle("edge-feet", "Rubber feet")
      }
    }

  @Test
  fun theWordsOfThePicturesFinerSwitch() =
    runDesktopComposeUiTest(1400, 900) {
      withEditor(PreviewExamples.g) {
        onNodeWithTag("grid-pictures").performScrollTo().performClick()
        awaitTag("pictures-dialog")
        assertWordsToggle("picture-star_of_david-finer", "Finer")
      }
    }

  @Test
  fun theWordsOfTheShopsSwitches() =
    runDesktopComposeUiTest(1280, 900) {
      setContent { App(FakePlatform().graph) }
      onNodeWithTag("rail-shop").performClick()
      waitForIdle()
      assertWordsToggle("shop-has-bandsaw", "I have a bandsaw")
      assertWordsToggle("shop-planerMaxWidth-switch", "I have one: Planer width")
    }

  @Test
  fun theWordsOfTheRatingOverride() =
    runDesktopComposeUiTest(1280, 1000) {
      setContent { App(FakePlatform().graph) }
      onNodeWithTag("rail-woods").performClick()
      waitForIdle()
      onNodeWithTag("woods-add-custom").performClick()
      onNodeWithTag("custom-janka").performTextReplacement("1200")
      assertWordsToggle("custom-override", "Override the rating")
    }
}
