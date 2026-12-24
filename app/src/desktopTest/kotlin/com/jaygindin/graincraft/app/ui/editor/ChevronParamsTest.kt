package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.enterText
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

private const val WIDE = 1400
private const val TALL = 900

/** The chevron pattern's fields: stripes, column width and the angle's field and slider. */
@OptIn(ExperimentalTestApi::class)
class ChevronParamsTest {
  private fun LiveEditor.chevron(): PatternSpec.Chevron =
    viewModel.state.value.design.pattern as PatternSpec.Chevron

  /** The slider's value, as the semantics report it. */
  private fun ComposeUiTest.sliderValue(): Float =
    onNodeWithTag("chevron-angle-slider")
      .performScrollTo()
      .fetchSemanticsNode()
      .config[SemanticsProperties.ProgressBarRangeInfo]
      .current

  private fun ComposeUiTest.dragSliderTo(value: Float) {
    onNodeWithTag("chevron-angle-slider").performScrollTo().performSemanticsAction(
      SemanticsActions.SetProgress,
    ) {
      it(value)
    }
  }

  @Test
  fun angleSliderAndFieldAgree() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        assertEquals(45f, sliderValue())
        assertEquals("45", textOf("chevron-angle"))

        dragSliderTo(38f)
        awaitUntil { editor.chevron().angleDegrees == 38 }
        awaitUntil { textOf("chevron-angle") == "38" }

        onNodeWithTag("chevron-angle").performScrollTo().performTextReplacement("52")
        awaitUntil { editor.chevron().angleDegrees == 52 }
        awaitUntil { sliderValue() == 52f }
      }
    }

  @Test
  fun angleOutOfRangeShowsError() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        onNodeWithTag("chevron-angle").performScrollTo().performTextReplacement("29")
        awaitUntil {
          editor.viewModel.state.value.compile is CompileResult.Failed &&
            allText().contains("from 30° to 60°")
        }
        assertEquals(29, editor.chevron().angleDegrees)
        // The message sits under the angle field itself.
        assertContains(
          textOf("chevron-angle-message"),
          "The stripe angle must be a whole number of degrees from 30° to 60°.",
        )
        // The slider stays on its nearest end.
        assertEquals(30f, sliderValue())
      }
    }

  @Test
  fun changingAngleUpdatesLumber() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        onNodeWithTag("tab-lumber").performClick()
        awaitTag("lumber-total")
        val lumber = textOf("lumber-total")
        onNodeWithTag("chevron-angle").performScrollTo().performTextReplacement("30")
        awaitUntil { textOf("lumber-total") != lumber }
        assertNotEquals(lumber, textOf("lumber-total"))
      }
    }

  @Test
  fun sliderValueJustUnderADegreeLandsOnTheNearestOne() {
    assertEquals(38, sliderDegrees(37.9999f))
    assertEquals(38, sliderDegrees(38.0001f))
    assertEquals(30, sliderDegrees(30f))
    assertEquals(60, sliderDegrees(59.99999f))
  }

  @Test
  fun columnAndStripsEditThePattern() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        onNodeWithTag("chevron-column").performScrollTo().enterText("2")
        awaitUntil { editor.chevron().targetColumn == inch(2) }
        onNodeWithTag("strip-add").performScrollTo().performClick()
        awaitUntil { editor.chevron().strips.size == 3 }
      }
    }
}
