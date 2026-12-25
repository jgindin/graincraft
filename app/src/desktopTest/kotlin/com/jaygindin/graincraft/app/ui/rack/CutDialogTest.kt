package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.App
import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.enterText
import com.jaygindin.graincraft.app.testutil.inch
import com.jaygindin.graincraft.app.testutil.mockupRack
import com.jaygindin.graincraft.app.testutil.openWood
import com.jaygindin.graincraft.app.testutil.surfaced
import com.jaygindin.graincraft.core.stock.RemovalReason
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class CutDialogTest {
  private fun cutWalnut(test: ComposeUiTest.(FakePlatform) -> Unit) =
    runDesktopComposeUiTest(1280, 1000) {
      val platform = FakePlatform(FakeWorkspaceStore(rack = RackLoad.Ready(mockupRack())))
      setContent { App(platform.graph) }
      onNodeWithTag("rail-rack").performClick()
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_4").performClick()
      onNodeWithTag("piece-cut").performClick()
      waitForIdle()
      test(platform)
    }

  private fun ComposeUiTest.addLeftover(length: String) {
    onNodeWithTag("cut-add-leftover").performClick()
    onNodeWithTag("cut-leftover-0-length").enterText(length)
    waitForIdle()
  }

  @Test
  fun cutKeepsMarkAndLabelsLeftovers() = cutWalnut { platform ->
    onNodeWithTag("cut-marked-length").enterText("10")
    addLeftover("8")
    onNodeWithTag("cut-save").performClick()
    waitForIdle()
    val pieces = platform.store.savedRacks.last().pieces
    val walnut = pieces.single { it.id == "wal-4" }
    assertEquals("WAL 4", walnut.label.toString())
    assertEquals(surfaced(inch(0, 13, 16), inch(2, 1, 2), inch(10)), walnut.size)
    // WAL 4.1 is already a leftover of WAL 4, so the next is 4.2.
    val leftover = pieces.single { it.label.toString() == "WAL 4.2" }
    assertEquals(surfaced(inch(0, 13, 16), inch(2, 1, 2), inch(8)), leftover.size)
    assertEquals("wal-4", leftover.parentId)
    assertEquals("offcut bin 2", leftover.location)
    onNodeWithTag("rack-row-WAL_4.2").assertExists()
  }

  @Test
  fun usedUpRemovesMarked() = cutWalnut { platform ->
    onNodeWithTag("cut-used-up").performClick()
    onNodeWithTag("cut-marked-length").assertDoesNotExist()
    addLeftover("8")
    onNodeWithTag("cut-save").performClick()
    waitForIdle()
    val pieces = platform.store.savedRacks.last().pieces
    assertEquals(RemovalReason.USED, pieces.single { it.id == "wal-4" }.removed?.reason)
    assertEquals("wal-4", pieces.single { it.label.toString() == "WAL 4.2" }.parentId)
    onNodeWithTag("rack-row-WAL_4").assertDoesNotExist()
  }

  @Test
  fun leftoverLargerThanParentRefused() = cutWalnut { platform ->
    addLeftover("25")
    onNodeWithText("A leftover can't be bigger than the piece it was cut from.").assertExists()
    onNodeWithTag("cut-save").assertIsNotEnabled()
    onNodeWithTag("cut-leftover-0-length").enterText("20")
    onNodeWithTag("cut-save").assertIsEnabled()
    onNodeWithTag("cut-remove-leftover-0").performClick()
    onNodeWithTag("cut-leftover-0-length").assertDoesNotExist()
    assertEquals(0, platform.store.savedRacks.size)
  }

  @Test
  fun nothingToSaveUntilSomethingChanges() = cutWalnut {
    // Saving the piece's own size with no leftovers records no cut.
    onNodeWithTag("cut-save").assertIsNotEnabled()
    onNodeWithTag("cut-marked-length").enterText("20")
    onNodeWithTag("cut-save").assertIsNotEnabled()
    onNodeWithTag("cut-marked-length").enterText("19")
    onNodeWithTag("cut-save").assertIsEnabled()
  }
}
