package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.App
import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.mockupRack
import com.jaygindin.graincraft.app.testutil.openWood
import com.jaygindin.graincraft.core.stock.Removal
import com.jaygindin.graincraft.core.stock.RemovalReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class RemoveDialogTest {
  private fun rack(test: ComposeUiTest.(FakePlatform) -> Unit) =
    runDesktopComposeUiTest(1280, 1000) {
      val store = FakeWorkspaceStore(rack = RackLoad.Ready(mockupRack()))
      val platform = FakePlatform(store, nowMillis = 77L)
      setContent { App(platform.graph) }
      onNodeWithTag("rail-rack").performClick()
      waitForIdle()
      test(platform)
    }

  @Test
  fun removeSaysLabelRetired() = rack { platform ->
    openWood("american-cherry")
    onNodeWithTag("rack-row-CHE_1").performClick()
    onNodeWithTag("piece-remove").performClick()
    onNodeWithTag("remove-text").assertTextContains("CHE 1", substring = true)
    onNodeWithTag("remove-text").assertTextContains("never", substring = true)
    onNodeWithTag("remove-reason-discarded").performClick()
    onNodeWithTag("remove-note").performTextReplacement("split end to end")
    onNodeWithTag("remove-confirm").performClick()
    waitForIdle()
    val cherry = platform.store.savedRacks.last().pieces.single { it.id == "che-1" }
    assertEquals(Removal(77L, RemovalReason.DISCARDED, "split end to end"), cherry.removed)
    onNodeWithTag("rack-row-CHE_1").assertDoesNotExist()
  }

  @Test
  fun usedIsTheDefaultReason() = rack { platform ->
    openWood("black-walnut")
    onNodeWithTag("rack-row-WAL_4.1").performClick()
    onNodeWithTag("piece-remove").performClick()
    onNodeWithTag("remove-confirm").performClick()
    waitForIdle()
    val piece = platform.store.savedRacks.last().pieces.single { it.id == "wal-4-1" }
    assertEquals(RemovalReason.USED, piece.removed?.reason)
  }

  @Test
  fun restore() = rack { platform ->
    onNodeWithTag("rack-show-removed").performClick()
    openWood("black-walnut")
    onNodeWithTag("rack-row-WAL_3").performClick()
    onNodeWithTag("piece-remove").assertDoesNotExist()
    onNodeWithTag("piece-restore").performClick()
    waitForIdle()
    assertNull(platform.store.savedRacks.last().pieces.single { it.id == "wal-3" }.removed)
    onNodeWithTag("rack-show-removed").performClick()
    onNodeWithTag("rack-row-WAL_3").assertExists()
  }
}
