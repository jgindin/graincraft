package com.gindin.graincraft.app.viewer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.StoredDesign
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.library.awaitLumber
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.core.design.DesignJson
import com.gindin.graincraft.core.stock.Rack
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

  @Test
  fun aCardSaysWhetherTheLumberIsThereAndThereIsNoFilter() {
    val platform = platformWithBoards()
    platform.store.rack = RackLoad.Ready(Rack(PlanLumber.w + PlanLumber.map2))
    viewer(PHONE, platform) {
      awaitLumber("walnut")
      onNodeWithTag("design-lumber-walnut", useUnmergedTree = true)
        .assertTextEquals("You have the lumber")
      onNodeWithTag("design-lumber-oak", useUnmergedTree = true)
        .assertTextContains("BF Red Oak", substring = true)
      onNodeWithTag("library-can-build").assertDoesNotExist()
    }
  }

  @Test
  fun anOpenPieceNamesTheOtherDesignThatPlansOnIt() {
    val platform = platformWithBoards()
    platform.store.designs["copy"] =
      platform.store.designs.getValue("walnut").copy(id = "copy", name = "Cherry checkerboard")
    platform.store.rack = RackLoad.Ready(Rack(PlanLumber.w))
    viewer(PHONE, platform) {
      tap("design-card-walnut")
      tap("tab-lumber")
      awaitTag("plan-piece-wal14")
      tap("plan-piece-wal14")
      awaitUntil {
        onAllNodesWithText("Cherry checkerboard also plans on this piece.")
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
    }
  }
}
