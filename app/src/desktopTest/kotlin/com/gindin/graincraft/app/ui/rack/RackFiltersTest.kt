package com.gindin.graincraft.app.ui.rack

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.gindin.graincraft.app.testutil.openWood
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RackFiltersTest {
  /** Android keeps the screen's saved state when it ends the process, and no view model. */
  @Test
  fun theControlsSayWhatANewViewModelShows() = runComposeUiTest {
    val store = mockupStore()
    var viewModel = rackViewModel(store)
    var registry = SaveableStateRegistry(null) { true }
    var shown by mutableStateOf(true)
    setContent {
      if (shown) {
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
          GrainCraftTheme(false) { RackScreen(viewModel) }
        }
      }
    }
    fun removedIsTicked() =
      onNodeWithTag("rack-show-removed")
        .fetchSemanticsNode()
        .config
        .getOrNull(SemanticsProperties.ToggleableState) == ToggleableState.On
    openWood("black-walnut")
    onNodeWithTag("rack-show-removed").performClick()
    onNodeWithTag("rack-search").performTextReplacement("bin 2")
    onNodeWithTag("rack-search").assertTextContains("bin 2")
    assertEquals(true, removedIsTicked())
    onNodeWithTag("rack-wood-american-cherry").assertDoesNotExist()

    val saved = runOnIdle { registry.performSave() }
    shown = false
    waitForIdle()
    registry = SaveableStateRegistry(saved) { true }
    viewModel = rackViewModel(store)
    shown = true
    waitForIdle()

    // The wood opened before tells that the saved state came back.
    onNodeWithTag("rack-row-WAL_4").assertExists()
    onNodeWithTag("rack-wood-american-cherry").assertExists()
    onNodeWithTag("rack-search").assertTextContains("Search label, wood, location…")
    onNodeWithTag("rack-row-WAL_3").assertDoesNotExist()
    assertEquals(false, removedIsTicked())
  }
}
