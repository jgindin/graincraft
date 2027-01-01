package com.gindin.graincraft.app.ui.library

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.gindin.graincraft.app.App
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.StoredDesign
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import kotlin.test.Test

/** What the cards say of the lumber, and the filter by it. */
@OptIn(ExperimentalTestApi::class)
class LibraryCanBuildTest {
  /** Example A, short of maple, and a narrow walnut board that W's lumber makes. */
  private fun platformWithLumber(pieces: List<StockPiece> = PlanLumber.w) =
    FakePlatform(storeWith(pieces)).apply {
      store.designs["a"] = PreviewExamples.a.copy(id = "a", name = "Checkerboard")
      store.designs["walnut"] = walnutBoard()
    }

  @Test
  fun aCardSaysWhetherTheLumberIsThere() = runComposeUiTest {
    setContent { App(platformWithLumber().graph) }
    awaitLumber("a")
    onNodeWithTag("design-lumber-a", useUnmergedTree = true)
      .assertTextEquals("Short 2.7 BF Hard Maple")
    onNodeWithTag("design-lumber-walnut", useUnmergedTree = true)
      .assertTextEquals("You have the lumber")
  }

  @Test
  fun withoutLumberTheLibraryIsAsItWas() {
    for (locked in listOf(false, true)) runComposeUiTest {
      val platform = platformWithLumber(emptyList())
      if (locked) platform.store.rack = RackLoad.Newer
      setContent { App(platform.graph) }
      awaitTag("design-card-a")
      onNodeWithTag("library-can-build").assertDoesNotExist()
      onNodeWithTag("design-lumber-a", useUnmergedTree = true).assertDoesNotExist()
    }
  }

  @Test
  fun canBuildNowShowsOnlyTheDesignsTheLumberMakes() = runComposeUiTest {
    val platform = platformWithLumber()
    platform.store.unreadable += StoredDesign.Unreadable("broken.graincraft.json", "Unexpected end")
    setContent { App(platform.graph) }
    awaitTag("library-can-build")
    onNodeWithTag("library-can-build").assertIsNotSelected().performClick().assertIsSelected()
    onNodeWithTag("design-card-walnut").assertExists()
    onNodeWithTag("design-card-a").assertDoesNotExist()
    onNodeWithTag("unreadable-broken.graincraft.json").assertDoesNotExist()

    // Another screen and back: the choice is kept.
    onNodeWithTag("rail-shop").performClick()
    onNodeWithTag("rail-designs").performClick()
    onNodeWithTag("library-can-build").assertIsSelected().performClick()
    onNodeWithTag("design-card-a").assertExists()
    onNodeWithTag("unreadable-broken.graincraft.json").assertExists()
  }

  @Test
  fun canBuildNowSaysWhenThereIsNone() = runComposeUiTest {
    val platform = platformWithLumber()
    platform.store.designs.remove("walnut")
    setContent { App(platform.graph) }
    awaitTag("library-can-build")
    onNodeWithText(NONE).assertDoesNotExist()
    onNodeWithTag("library-can-build").performClick()
    onNodeWithText(NONE).assertExists()
    onNodeWithTag("library-can-build").performClick()
    onNodeWithText(NONE).assertDoesNotExist()
    onNodeWithTag("design-card-a").assertExists()
  }

  /** The library's designs as [state] has them, none of them planned yet, with the filter on. */
  private fun filtered(state: LibraryState, check: ComposeUiTest.() -> Unit) = runComposeUiTest {
    setContent {
      GrainCraftTheme(false) {
        LibraryContent(
          state,
          LibraryLumber(emptyMap(), CanBuildFilter(on = true) {}),
          remember { SnackbarHostState() },
          onImport = {},
          onOpen = {},
          edits = null,
        )
      }
    }
    check()
  }

  /** Nothing has been found to be out of reach while the plans are still being made. */
  @Test
  fun canBuildNowWaitsForThePlansBeforeItSaysThereIsNone() {
    val items = listOf(LibraryItem("a", "A", "", 0, PreviewExamples.compile(PreviewExamples.a)))
    filtered(LibraryState(items, loaded = true)) {
      onNodeWithTag("design-card-a").assertDoesNotExist()
      onNodeWithText(NONE).assertDoesNotExist()
    }
  }

  @Test
  fun withOnlyUnreadableFilesThereIsNothingToFilter() {
    val broken = listOf(StoredDesign.Unreadable("broken.graincraft.json", "Unexpected end"))
    filtered(LibraryState(unreadable = broken, loaded = true)) {
      onNodeWithTag("library-can-build").assertDoesNotExist()
      onNodeWithTag("unreadable-broken.graincraft.json").assertExists()
    }
  }

  /** With the chip gone there is no way to turn the filter off. */
  @Test
  fun theFilterStopsWhenTheLumberIsGone() = runComposeUiTest {
    val platform = platformWithLumber()
    setContent { App(platform.graph) }
    awaitTag("library-can-build")
    onNodeWithTag("library-can-build").performClick()
    onNodeWithTag("design-card-a").assertDoesNotExist()

    platform.store.changeOutside { rack = RackLoad.Ready(Rack()) }
    awaitTag("design-card-a")
    onNodeWithTag("library-can-build").assertDoesNotExist()
    onNodeWithTag("design-card-walnut").assertExists()
  }

  private companion object {
    const val NONE = "No design can be built from your lumber yet."
  }
}
