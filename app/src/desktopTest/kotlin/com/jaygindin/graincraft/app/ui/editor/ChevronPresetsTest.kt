package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WIDE = 1400
private const val TALL = 900

/** The chevron's presets: only those that build at the current column, angle and shop. */
@OptIn(ExperimentalTestApi::class)
class ChevronPresetsTest {
  private fun LiveEditor.chevron(): PatternSpec.Chevron =
    viewModel.state.value.design.pattern as PatternSpec.Chevron

  /**
   * Waits until the compile is of the pattern as it is now, or has failed since [before]. Right
   * after an edit the previous pattern's compile is still the latest, so waiting for any compile
   * would read that one instead.
   */
  private fun ComposeUiTest.awaitCompileOfCurrent(editor: LiveEditor, before: CompileResult?) {
    awaitUntil {
      val state = editor.viewModel.state.value
      when (val compile = state.compile) {
        is CompileResult.Ok -> compile.compiled.design.pattern == state.design.pattern
        is CompileResult.Failed -> compile !== before
        null -> false
      }
    }
  }

  /** Preset menu items that are enabled, by tag suffix. */
  private fun ComposeUiTest.enabledPresets(): List<String> =
    listOf("uniform", "alternating", "mirror", "fibonacci", "pinstripe").filter {
      onNodeWithTag("stripe-preset-$it")
        .fetchSemanticsNode()
        .config
        .getOrNull(SemanticsProperties.Disabled) == null
    }

  @Test
  fun fibonacciPresetIsDisabledAtTheDefaultColumn() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        onNodeWithTag("stripe-presets").performScrollTo().performClick()
        awaitTag("stripe-preset-fibonacci")
        onNodeWithTag("stripe-preset-fibonacci").assertIsNotEnabled()
        onNodeWithTag("stripe-preset-uniform").assertIsEnabled()
        assertContains(allText(), "Would not fit")
        // Picking a disabled preset changes nothing.
        val before = editor.chevron().strips
        onNodeWithTag("stripe-preset-fibonacci").performClick()
        assertEquals(before, editor.chevron().strips)
      }
    }

  /**
   * Every enabled preset, at several columns, leaves a board that compiles. Shallower angles make
   * deeper rows, so the same strips can fit at 60° and not at 30°.
   */
  private fun enabledPresetsCompileAt(angle: Int) =
    runDesktopComposeUiTest(WIDE, TALL) {
      run {
        listOf("1/2", "1-1/2", "3", "4").forEach { column ->
          val design =
            PreviewExamples.e.copy(
              pattern =
                (PreviewExamples.e.pattern as PatternSpec.Chevron).copy(angleDegrees = angle),
            )
          withEditor(design) { editor ->
            val opened = editor.viewModel.state.value.compile
            onNodeWithTag("chevron-column").performScrollTo().performTextReplacement(column)
            awaitCompileOfCurrent(editor, opened)
            assertTrue(editor.viewModel.state.value.compile is CompileResult.Ok, "column $column")
            onNodeWithTag("stripe-presets").performScrollTo().performClick()
            awaitTag("stripe-preset-uniform")
            val enabled = enabledPresets()
            enabled.forEach { tag ->
              val vm = editor.viewModel
              val before = vm.state.value.compile
              onNodeWithTag("stripe-preset-$tag").performClick()
              awaitCompileOfCurrent(editor, before)
              assertTrue(
                vm.state.value.compile is CompileResult.Ok,
                "preset $tag at $angle degrees, column $column: ${vm.state.value.compile}",
              )
              val preset = vm.state.value.compile
              vm.undo()
              awaitCompileOfCurrent(editor, preset)
              onNodeWithTag("stripe-presets").performScrollTo().performClick()
              awaitTag("stripe-preset-uniform")
            }
          }
        }
      }
    }

  @Test fun anEnabledPresetNeverCompilesToAnErrorAt30() = enabledPresetsCompileAt(30)

  @Test fun anEnabledPresetNeverCompilesToAnErrorAt45() = enabledPresetsCompileAt(45)

  @Test fun anEnabledPresetNeverCompilesToAnErrorAt60() = enabledPresetsCompileAt(60)
}
