package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.enterText
import com.jaygindin.graincraft.app.testutil.press
import com.jaygindin.graincraft.app.testutil.typeText
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

private const val WIDE = 1400
private const val TALL = 900

/** A chevron's stripe angle, typed in its field and dragged on its slider. */
@OptIn(ExperimentalTestApi::class)
class ChevronAngleTest {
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

        onNodeWithTag("chevron-angle").performScrollTo().enterText("52")
        awaitUntil { editor.chevron().angleDegrees == 52 }
        awaitUntil { sliderValue() == 52f }
      }
    }

  @Test
  fun aTypedAngleIsOneStepOnceItIsWhole() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        // "5" is a whole number too, but not the angle being typed.
        onNodeWithTag("chevron-angle").performScrollTo().typeText("52")
        waitForIdle()
        assertEquals(45, editor.chevron().angleDegrees)
        assertEquals("52", textOf("chevron-angle"))
        onNodeWithTag("chevron-angle").press(Key.Enter)
        waitForIdle()
        assertEquals(52, editor.chevron().angleDegrees)

        // Leaving the field commits as well, as a step of its own.
        onNodeWithTag("chevron-angle").typeText("40")
        onNodeWithTag("chevron-column").requestFocus()
        waitForIdle()
        assertEquals(40, editor.chevron().angleDegrees)

        editor.viewModel.undo()
        assertEquals(52, editor.chevron().angleDegrees)
        editor.viewModel.undo()
        assertEquals(45, editor.chevron().angleDegrees)
      }
    }

  @Test
  fun textThatIsNotAnAngleSaysSoAndIsDropped() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        onNodeWithTag("chevron-angle").performScrollTo().typeText("5x")
        waitForIdle()
        assertEquals("Enter a whole number of degrees", textOf("chevron-angle-message"))

        onNodeWithTag("chevron-column").requestFocus()
        waitForIdle()
        assertEquals("45", textOf("chevron-angle"))
        assertEquals(45, editor.chevron().angleDegrees)
      }
    }

  @Test
  fun escapeGoesBackToTheAngleInTheDesign() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        onNodeWithTag("chevron-angle").performScrollTo().typeText("52")
        onNodeWithTag("chevron-angle").press(Key.Escape)
        waitForIdle()
        assertEquals("45", textOf("chevron-angle"))

        onNodeWithTag("chevron-column").requestFocus()
        waitForIdle()
        assertEquals(45, editor.chevron().angleDegrees)
      }
    }

  @Test
  fun theSliderReplacesAnAngleStillBeingTyped() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        onNodeWithTag("chevron-angle").performScrollTo().typeText("52")
        dragSliderTo(38f)
        waitForIdle()
        assertEquals("38", textOf("chevron-angle"))

        onNodeWithTag("chevron-column").requestFocus()
        waitForIdle()
        assertEquals(38, editor.chevron().angleDegrees)
      }
    }

  @Test
  fun angleOutOfRangeShowsError() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        onNodeWithTag("chevron-angle").performScrollTo().enterText("29")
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
}
