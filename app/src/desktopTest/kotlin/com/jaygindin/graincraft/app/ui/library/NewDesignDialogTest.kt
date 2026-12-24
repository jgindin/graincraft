package com.jaygindin.graincraft.app.ui.library

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals

/** The new-design dialog's three grains and the patterns each allows. */
@OptIn(ExperimentalTestApi::class)
class NewDesignDialogTest {
  @Test
  fun faceGrainOffersStripesAndBookmatch() = runComposeUiTest {
    val created = mutableListOf<Pair<GrainMode, PatternKind>>()
    setContent {
      GrainCraftTheme(false) {
        NewDesignDialog(onCreate = { _, mode, kind, _ -> created += mode to kind }, onDismiss = {})
      }
    }
    onNodeWithTag("new-pattern-bookmatch").assertIsNotEnabled()
    onNodeWithTag("new-grain-face").performClick()
    // The checkerboard can't be face grain, so the choice moves to stripes.
    onNodeWithTag("new-pattern-stripes").assertIsEnabled().assertIsSelected()
    onNodeWithTag("new-pattern-bookmatch").assertIsEnabled()
    PatternKind.entries
      .filter { it != PatternKind.STRIPES && it != PatternKind.BOOKMATCH }
      .forEach { onNodeWithTag("new-pattern-${it.name.lowercase()}").assertIsNotEnabled() }

    onNodeWithTag("new-pattern-bookmatch").performClick()
    onNodeWithTag("new-name").performTextInput("Serving board")
    onNodeWithTag("new-create").performClick()
    assertEquals(listOf(GrainMode.FACE_GRAIN to PatternKind.BOOKMATCH), created)

    // Back to end grain, the bookmatch can't stay chosen.
    onNodeWithTag("new-grain-end").performClick()
    onNodeWithTag("new-pattern-bookmatch").assertIsNotEnabled()
    onNodeWithTag("new-create").performClick()
    assertEquals(GrainMode.END_GRAIN to PatternKind.STRIPES, created.last())
  }

  @Test
  fun halfInchCustomThicknessOnlyForFaceGrain() = runComposeUiTest {
    val created = mutableListOf<Pair<GrainMode, Dimensions>>()
    setContent {
      GrainCraftTheme(false) {
        NewDesignDialog(onCreate = { _, mode, _, size -> created += mode to size }, onDismiss = {})
      }
    }
    onNodeWithTag("new-name").performTextInput("Cheese board")
    onNodeWithTag("new-size-custom").performClick()
    onNodeWithTag("new-custom-length").performTextInput("12")
    onNodeWithTag("new-custom-width").performTextInput("8")
    onNodeWithTag("new-custom-thickness").performTextInput("1/2")

    // End grain, the default, starts at 3/4".
    onNodeWithText("Use 3/4\" to 3\"").assertExists()
    onNodeWithTag("new-create").assertIsNotEnabled()

    onNodeWithTag("new-grain-face").performClick()
    onNodeWithText("Use 3/4\" to 3\"").assertDoesNotExist()
    onNodeWithTag("new-create").assertIsEnabled().performClick()
    assertEquals(
      listOf(
        GrainMode.FACE_GRAIN to
          Dimensions(Length.inches(12), Length.inches(8), Length.inches(0, 1, 2)),
      ),
      created,
    )
  }
}
