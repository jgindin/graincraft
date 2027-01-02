package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.App
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.openWood
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.viewer.PHONE
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.app.viewer.viewer
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.recordCuts
import com.gindin.graincraft.core.sync.RackSide
import com.gindin.graincraft.core.sync.combineRacks
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the whole app shows once a sync has combined this device's lumber with another's. */
@OptIn(ExperimentalTestApi::class)
class CombinedBoardsTest {
  private val walnut = PreviewExamples.a.copy(id = "mine", name = "Walnut end grain")
  private val cherry = PreviewExamples.a.copy(id = "theirs", name = "Cherry checkerboard")
  private val lumber = Rack(PlanLumber.w)

  private fun platform(rack: Rack) =
    FakePlatform(storeOf(rack)).apply {
      store.designs["mine"] = walnut
      store.designs["theirs"] = cherry
    }

  private fun FakePlatform.rack() = (store.rack as RackLoad.Ready).rack

  /** Brings in what another device made of [lumber], as a sync does while the app is open. */
  private fun ComposeUiTest.sync(platform: FakePlatform, base: Rack, there: Rack) {
    val combined = combineRacks(base, RackSide(platform.rack(), 1), RackSide(there, 2)).rack
    platform.store.changeOutside { rack = RackLoad.Ready(combined) }
    waitForIdle()
  }

  private fun app(rack: Rack, check: ComposeUiTest.(FakePlatform) -> Unit) {
    val platform = platform(rack)
    runDesktopComposeUiTest(1400, 1000) {
      setContent { App(platform.graph) }
      check(platform)
    }
  }

  private fun ComposeUiTest.openLumberTab() {
    tap("rail-lumber")
    openWood("black-walnut")
    tap("rack-row-WAL_14")
    tap("piece-open-board")
    awaitTag("tab-lumber")
    tap("tab-lumber")
  }

  @Test
  fun aPieceThatWentToABoardStartedFirstIsToldOf() =
    app(lumber.started(walnut, "1", at = 9)) { platform ->
      openLumberTab()
      awaitTag("plan-piece-wal14")
      sync(platform, lumber, lumber.started(cherry, "2", at = 5))
      awaitTag("board-lost-wal14")
      onNodeWithTag("board-lost-wal14")
        .assertTextEquals("WAL 14 went to Cherry checkerboard, which was started first.")
      assertEquals(setOf("2"), platform.rack().claims().values.map { it.id }.toSet())
    }

  @Test
  fun aPieceCutOnTwoDevicesAsksToBeChecked() {
    val base = lumber.started(walnut, "1")
    fun cut(id: String, at: Long) =
      base.recordCuts("1", "wal14", RecordedCuts(PlanLumber.wal14.size), { id }, at)
    app(cut("here", 20)) { platform ->
      tap("rail-lumber")
      openWood("black-walnut")
      sync(platform, base, cut("there", 21))
      awaitTag("rack-leftovers-checked-WAL_14")
      onNodeWithTag("rack-row-WAL_14")
        .assertTextContains("Cut on two devices. Check its leftovers.", substring = true)
      tap("rack-leftovers-checked-WAL_14")
      assertEquals(false, platform.rack().pieces.any { it.checkLeftovers })
      assertEquals(2, platform.rack().builds.single().cuts.size)
    }
  }

  @Test
  fun aDesignStartedOnTwoDevicesIsOneBoard() =
    app(lumber.started(walnut, "1", at = 9)) { platform ->
      openLumberTab()
      awaitTag("plan-piece-wal14")
      sync(platform, lumber, lumber.started(walnut, "2", at = 5))
      onNodeWithTag("board-menu").assertExists()
      onNodeWithTag("board-lost-wal14").assertDoesNotExist()
      assertEquals(listOf("2"), platform.rack().builds.map { it.id })
      tap("plan-piece-wal14")
      onNodeWithTag("plan-cuts-wal14").assertExists()
    }

  @Test
  fun thePhoneTellsOfALostPieceToo() {
    val here = lumber.started(walnut, "1", at = 9)
    val there = lumber.started(cherry, "2", at = 5)
    val both = combineRacks(lumber, RackSide(here, 1), RackSide(there, 2)).rack
    viewer(PHONE, platform(both)) {
      tap("nav-designs")
      tap("design-card-mine")
      awaitTag("tab-lumber")
      tap("tab-lumber")
      awaitTag("board-lost-wal14")
      onNodeWithTag("board-lost-wal14")
        .assertTextEquals("WAL 14 went to Cherry checkerboard, which was started first.")
    }
  }

  /** Another device cut the piece whose cuts are being written down here. */
  @Test
  fun anOpenRecordOfCutsClosesWhenThePieceWasCutElsewhere() {
    val base = lumber.started(walnut, "1")
    app(base) { platform ->
      tap("rail-lumber")
      openWood("black-walnut")
      tap("rack-row-WAL_14")
      tap("piece-cut")
      onNodeWithTag("cut-save").assertExists()
      val there =
        base.recordCuts("1", "wal14", RecordedCuts(PlanLumber.wal14.size), { "there" }, 21)
      // This device has something of its own to combine.
      val here = base.edit("wal9", PlanLumber.wal9.size, "bin 2", null, "")
      val combined = combineRacks(base, RackSide(here, 1), RackSide(there, 2)).rack
      platform.store.changeOutside { rack = RackLoad.Ready(combined) }
      waitUntil { onAllNodesWithTag("cut-save").fetchSemanticsNodes().isEmpty() }
      assertEquals(1, platform.rack().builds.single().cuts.size)
    }
  }
}
