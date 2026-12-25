package com.jaygindin.graincraft.app.ui.components

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.App
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test

/**
 * The app's screens and dialogs that scroll up and down show a scrollbar, so it is plain they
 * scroll.
 */
@OptIn(ExperimentalTestApi::class)
class ScreenScrollbarsTest {
  private fun inApp(block: ComposeUiTest.() -> Unit) =
    runDesktopComposeUiTest(1280, 800) {
      val platform = FakePlatform()
      platform.store.designs["a"] = PreviewExamples.a.copy(id = "a")
      setContent { App(platform.graph) }
      waitForIdle()
      block()
    }

  @Test
  fun theLibraryHasAScrollbar() = inApp {
    onNodeWithTag("library-scrollbar").assertExists()
  }

  @Test
  fun theWoodsListHasAScrollbar() = inApp {
    onNodeWithTag("rail-woods").performClick()
    onNodeWithTag("woods-scrollbar").assertExists()
  }

  @Test
  fun theCustomWoodDialogHasAScrollbar() = inApp {
    onNodeWithTag("rail-woods").performClick()
    onNodeWithTag("woods-add-custom").performClick()
    onNodeWithTag("custom-wood-scrollbar").assertExists()
  }

  @Test
  fun theShopHasAScrollbar() = inApp {
    onNodeWithTag("rail-shop").performClick()
    onNodeWithTag("shop-scrollbar").assertExists()
  }

  @Test
  fun theSettingsHaveAScrollbar() = inApp {
    onNodeWithTag("rail-settings").performClick()
    onNodeWithTag("settings-scrollbar").assertExists()
  }
}
