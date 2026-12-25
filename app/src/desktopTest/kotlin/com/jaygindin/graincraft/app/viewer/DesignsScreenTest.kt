package com.jaygindin.graincraft.app.viewer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.jaygindin.graincraft.app.data.StoredDesign
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.core.design.DesignJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DesignsScreenTest {
  @Test
  fun thereIsNoWayToMakeOrChangeADesign() {
    val platform = platformWithBoards()
    viewer(PHONE, platform) {
      onNodeWithTag("library-import").assertIsDisplayed()
      onNodeWithTag("library-new").assertDoesNotExist()
      onNodeWithTag("design-menu-walnut").assertDoesNotExist()
      onNodeWithTag("design-card-walnut").performClick()
      waitForIdle()
      assertTrue(platform.store.savedDesigns.isEmpty())
    }
  }

  @Test
  fun withNoDesignsItSaysToImportOne() =
    viewer(PHONE, FakePlatform()) {
      onNodeWithText("No designs yet").assertIsDisplayed()
      onNodeWithText("Import a design file.").assertIsDisplayed()
      onNodeWithTag("library-empty-new").assertDoesNotExist()
    }

  @Test
  fun anImportedDesignIsListedAndABadFileSaysWhy() {
    val platform = FakePlatform()
    viewer(PHONE, platform) {
      platform.dialogs.openResult = DesignJson.encode(oak.copy(id = "oak", name = "Oak stripes"))
      onNodeWithTag("library-import").performClick()
      waitForIdle()
      onNodeWithTag("design-card-oak").assertIsDisplayed()

      platform.dialogs.openResult = "{}"
      onNodeWithTag("library-import").performClick()
      waitForIdle()
      onNodeWithText("This is not a GrainCraft design file", substring = true).assertIsDisplayed()
      assertEquals(listOf("oak"), platform.store.savedDesigns.map { it.id })
    }
  }

  @Test
  fun aFileThatCannotBeOpenedIsListedWithItsReason() {
    val platform = FakePlatform()
    platform.store.unreadable += StoredDesign.Unreadable("broken.graincraft.json", "Unexpected end")
    viewer(PHONE, platform) {
      onNodeWithTag("unreadable-broken.graincraft.json").assertIsDisplayed()
      onNodeWithText("Unexpected end").assertIsDisplayed()
    }
  }
}
