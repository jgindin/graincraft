package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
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
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.RemovalReason
import kotlin.test.Test
import kotlin.test.assertEquals

/** Dialogs that are open while a sync changes the rack. */
@OptIn(ExperimentalTestApi::class)
class SyncedDialogTest {
  private fun open(rack: Rack, test: ComposeUiTest.(FakePlatform) -> Unit) =
    runDesktopComposeUiTest(1280, 1000) {
      val platform = FakePlatform(FakeWorkspaceStore(rack = RackLoad.Ready(rack)))
      setContent { App(platform.graph) }
      onNodeWithTag("rail-rack").performClick()
      waitForIdle()
      test(platform)
    }

  private fun FakePlatform.changeRack(change: (Rack) -> Rack) = store.changeOutside {
    rack = RackLoad.Ready(change((rack as RackLoad.Ready).rack))
  }

  @Test
  fun savingAnEditKeepsWhatASyncChangedMeanwhile() =
    open(mockupRack()) { platform ->
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_4").performClick()
      onNodeWithTag("piece-edit").performClick()
      val size = mockupRack().pieces.first { it.id == "wal-4" }.size
      platform.changeRack { it.edit("wal-4", size, "wall", 900, "") }
      waitUntil { onAllNodes(hasText("wall", substring = true)).fetchSemanticsNodes().isNotEmpty() }
      onNodeWithTag("piece-note").performTextReplacement("figured")
      onNodeWithTag("piece-save").performClick()
      waitForIdle()
      val piece = platform.store.savedRacks.last().pieces.first { it.id == "wal-4" }
      assertEquals(
        Triple("wall", 900L, "figured"),
        Triple(piece.location, piece.pricePerBoardFoot, piece.note),
      )
    }

  @Test
  fun aDialogClosesWhenItsPieceIsRemovedElsewhere() =
    open(mockupRack()) { platform ->
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_4").performClick()
      onNodeWithTag("piece-cut").performClick()
      waitForIdle()
      onNodeWithTag("cut-save").assertExists()
      platform.changeRack { it.remove("wal-4", RemovalReason.USED, "", 5) }
      waitUntil { onAllNodesWithTag("cut-save").fetchSemanticsNodes().isEmpty() }
      platform.changeRack { it.restore("wal-4") }
      waitUntil { onAllNodesWithTag("rack-row-WAL_4").fetchSemanticsNodes().isNotEmpty() }
      onNodeWithTag("cut-save").assertDoesNotExist()
    }
}
