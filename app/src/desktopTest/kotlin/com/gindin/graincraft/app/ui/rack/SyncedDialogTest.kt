package com.gindin.graincraft.app.ui.rack

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.App
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.mockupRack
import com.gindin.graincraft.app.testutil.openWood
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.started
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.loseClaims
import kotlin.test.Test
import kotlin.test.assertEquals

/** Dialogs that are open while a sync changes the rack. */
@OptIn(ExperimentalTestApi::class)
class SyncedDialogTest {
  private fun open(rack: Rack, test: ComposeUiTest.(FakePlatform) -> Unit) =
    runDesktopComposeUiTest(1280, 1000) {
      val platform = FakePlatform(FakeWorkspaceStore(rack = RackLoad.Ready(rack)))
      setContent { App(platform.graph) }
      onNodeWithTag("rail-lumber").performClick()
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
  fun recordingClosesWhenAnotherBoardTakesThePiece() =
    open(Rack(PlanLumber.w).started(PreviewExamples.a, "1")) { platform ->
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_14").performClick()
      onNodeWithTag("piece-cut").performClick()
      waitForIdle()
      onNodeWithTag("cut-strip-4").assertExists()
      platform.changeRack { it.loseClaims("wal14", LostReason.CLAIMED_ELSEWHERE) }
      waitUntil { onAllNodesWithTag("cut-save").fetchSemanticsNodes().isEmpty() }
      assertEquals(emptyList(), platform.store.savedRacks)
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
