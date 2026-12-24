package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.enterText
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

private const val WIDE = 1400
private const val TALL = 900

/** The chevron pattern's fields: stripes, column width and what the angle does to the lumber. */
@OptIn(ExperimentalTestApi::class)
class ChevronParamsTest {
  private fun LiveEditor.chevron(): PatternSpec.Chevron =
    viewModel.state.value.design.pattern as PatternSpec.Chevron

  @Test
  fun changingAngleUpdatesLumber() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.e) { editor ->
        onNodeWithTag("tab-lumber").performClick()
        awaitTag("lumber-total")
        val lumber = textOf("lumber-total")
        onNodeWithTag("chevron-angle").performScrollTo().enterText("30")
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
