@file:OptIn(ExperimentalTestApi::class)

package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Suggestions read the compiled board's roles, so right after a pattern switch, until the new
 * pattern has compiled, there is nothing to suggest from.
 */
class SuggestWoodsStaleTest {
  @Test
  fun aPatternSwitchWaitsForItsCompile() = runTest {
    val vm = editor(PreviewExamples.a)
    assertNotNull(vm.state.value.suggestionBoard)
    vm.choosePattern(PatternKind.TUMBLING_CUBES)
    // The checkerboard's compile, with its two roles, is still the latest one.
    assertEquals(2, (vm.state.value.compile as CompileResult.Ok).compiled.build.roles.size)
    assertNull(vm.state.value.suggestionBoard)
    assertEquals(emptyList(), vm.woodSuggester.suggest(emptyMap(), false, 0))
    advance(DEBOUNCE)
    assertEquals(3, assertNotNull(vm.state.value.suggestionBoard).build.roles.size)
    assertTrue(vm.woodSuggester.suggest(emptyMap(), false, 0).isNotEmpty())
  }

  @Test
  fun aGrainSwitchWaitsForItsCompile() = runTest {
    val vm = editor(PreviewExamples.b)
    vm.edit { it.copy(grainMode = GrainMode.END_GRAIN) }
    assertNull(vm.state.value.suggestionBoard)
    advance(DEBOUNCE)
    assertNotNull(vm.state.value.suggestionBoard)
  }

  @Test
  fun theButtonIsDisabledUntilTheNewPatternCompiles() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val gate = CountDownLatch(1)
      val gated: (BoardDesign, Woods, ShopProfile, UnitFormatter) -> CompileResult =
        { design, woods, profile, units ->
          if (design.pattern is PatternSpec.TumblingCubes)
            gate.await(WAIT_SECONDS, TimeUnit.SECONDS)
          DesignCompiler.compile(design, woods, profile, units)
        }
      withEditor(PreviewExamples.a, compile = gated) { editor ->
        onNodeWithTag("suggest-woods").performScrollTo().assertIsEnabled()
        editor.viewModel.choosePattern(PatternKind.TUMBLING_CUBES)
        waitForIdle()
        onNodeWithTag("suggest-woods").assertIsNotEnabled()
        gate.countDown()
        awaitUntil { editor.viewModel.state.value.suggestionBoard != null }
        onNodeWithTag("suggest-woods").performScrollTo().performClick()
        awaitTag("suggest-current-2")
      }
    }

  private companion object {
    const val WIDE = 1400
    const val TALL = 1000
    const val DEBOUNCE = 1_000L
    const val WAIT_SECONDS = 10L
  }
}
