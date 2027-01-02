package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.AppController
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.RackStore
import com.gindin.graincraft.app.testutil.enterText
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewHost
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.stock.loseClaims
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.LengthUnit
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.units.UnitFormatter
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private val a = PreviewExamples.compile(PreviewExamples.a)

/** What example W leaves of WAL 14, as core's tests of recording work it out by hand. */
private val end14 =
  PieceSize(PieceThickness.Rough(Nominal.EIGHT_QUARTER), inch(6, 1, 4), inch(26, 7, 8))
private val edge14 = surfaced(inch(1, 9, 16), inch(1, 1, 8), inch(23))

private val started = Rack(PlanLumber.w).started(PreviewExamples.a, "1")

/** Example V: all four strips from WAL 14, in two sections that each leave an offcut. */
private val long = Rack(listOf(PlanLumber.wal14)).started(PreviewExamples.a, "1")

private fun counting(): () -> String {
  var n = 0
  return { "new-${++n}" }
}

@OptIn(ExperimentalTestApi::class)
private fun recording(rack: Rack = started, check: ComposeUiTest.(PlannedBoard) -> Unit) =
  boardTab(emptyList(), { PlannedBoard(a, storeOf(rack), newId = counting()) }, check = check)

/** What the open dialog asks, and the labels it shows for it. */
private fun PlannedBoard.shown(): Pair<CutToRecord, CutLabels> {
  val cut = assertNotNull(lumber.finishing.recorder.recording.value)
  return cut to assertNotNull(cut.labelsIn(rackNow()))
}

private fun PlannedBoard.saveShown(): Boolean {
  val (cut, labels) = shown()
  return lumber.finishing.recorder.save(cut, labels)
}

private fun PlannedBoard.sizes(): List<Pair<String, PieceSize>> =
  rackNow().inRack().map { it.label.toString() to it.size }

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.assertClosed() =
  assertEquals(0, onAllNodesWithTag("cut-save").fetchSemanticsNodes().size)

/** Recording what came out of a piece that the board on show holds. */
@OptIn(ExperimentalTestApi::class)
class RecordCutsDialogTest {
  @Test
  fun aPieceRecordedAsOfferedLeavesWhatThePlanSays() = recording { board ->
    tap("plan-record-wal14")
    onNodeWithText("Record cuts of WAL 14").assertExists()
    onNodeWithText("The end left over, WAL 14").assertExists()
    onNodeWithTag("cut-used-up").assertIsOff()
    onNodeWithTag("cut-marked-length").assertTextContains("26-7/8\"")
    onNodeWithTag("cut-keep-0").assertIsOn().assertTextEquals("WAL 14.1")
    onNodeWithTag("cut-leftover-0-width").assertTextContains("1-1/8\"")
    onNodeWithText("Strips you got from it").assertExists()
    onNodeWithText("Untick a spoiled strip to plan it again.").assertExists()
    val size = """1-1/2" × 1-9/16" × 23""""
    for ((id, letter) in listOf(4 to "E", 5 to "F", 6 to "G")) {
      onNodeWithTag("cut-strip-$id").assertIsOn().assertTextEquals(letter, size)
    }
    tap("cut-save")
    assertClosed()
    assertEquals(
      listOf("WAL 9" to PlanLumber.wal9.size, "WAL 14" to end14, "WAL 14.1" to edge14),
      board.sizes(),
    )
    assertEquals(setOf("wal9"), board.claimed())
    onNodeWithTag("plan-piece-wal14-cut-1").assertTextEquals("WAL 14", "3 strips, cut")
    // It is done, so there is nothing of it left to record.
    onNodeWithTag("plan-record-wal14").assertDoesNotExist()
    onNodeWithTag("plan-record-wal9").assertExists()
  }

  /** Example Z, once the first board's piece is cut: what is left of it is in the list again. */
  @Test
  fun anotherBoardIsPlannedFromTheEndThatIsLeft() {
    var recorded = started
    recording { board ->
      tap("plan-record-wal14")
      tap("cut-save")
      recorded = board.rackNow()
    }
    val other = PreviewExamples.compile(walnutEndGrain)
    boardTab(emptyList(), { PlannedBoard(other, storeOf(recorded)) }) { board ->
      val planned = board.ready().plan.pieces.single()
      assertEquals("WAL 14" to end14, planned.piece.label.toString() to planned.piece.size)
      onNodeWithTag("plan-piece-wal14").assertExists()
      onNodeWithTag("board-start").assertIsEnabled()
    }
  }

  /** Its edge is 1/16" wide, and its end 7/8" long, which has no room for the label. */
  @Test
  fun aSliverIsNotTickedAndTheShortEndIsUsedUp() = recording { board ->
    tap("plan-record-wal9")
    onNodeWithTag("cut-used-up").assertIsOn()
    onNodeWithTag("cut-keep-0").assertIsOff().assertTextEquals("""Not kept: 1-5/8" × 1/16" × 23"""")
    onNodeWithTag("cut-leftover-0-width").assertDoesNotExist()
    // The end can be kept all the same, at its size.
    tap("cut-used-up")
    onNodeWithTag("cut-marked-length").assertTextContains("7/8\"")
    tap("cut-used-up")
    tap("cut-save")
    val gone = board.rackNow().pieces.single { it.id == "wal9" }
    assertEquals(RemovalReason.USED, gone.removed?.reason)
    assertEquals(2, board.rackNow().pieces.size)
  }

  @Test
  fun theSizesAreSavedAsCorrected() = recording { board ->
    tap("plan-record-wal14")
    onNodeWithTag("cut-marked-length").enterText("26")
    onNodeWithTag("cut-leftover-0-width").enterText("1")
    tap("cut-save")
    assertEquals(
      listOf(end14.copy(length = inch(26)), edge14.copy(width = inch(1))),
      board.sizes().drop(1).map { it.second },
    )
  }

  @Test
  fun aLeftoverBiggerThanItsPieceCantBe() = recording { board ->
    tap("plan-record-wal14")
    onNodeWithTag("cut-leftover-0-length").enterText("51")
    onNodeWithText("A leftover can't be bigger than the piece it was cut from.").assertExists()
    onNodeWithTag("cut-save").assertIsNotEnabled()
    // One that isn't kept is no matter.
    tap("cut-keep-0")
    onNodeWithTag("cut-save").assertIsEnabled()
    onNodeWithTag("cut-marked-length").enterText("51")
    onNodeWithTag("cut-save").assertIsNotEnabled()
    assertFalse(board.saveShown())
    assertEquals(started, board.rackNow())
  }

  /** The end is what the board needs, so it is claimed and cut a second time. */
  @Test
  fun aSpoiledStripIsOfferedFromTheEndOfTheSamePiece() = recording { board ->
    tap("plan-record-wal14")
    tap("cut-strip-5")
    onNodeWithTag("cut-strip-5").assertIsOff()
    tap("cut-save")
    onNodeWithTag("plan-piece-wal14-cut-1").assertTextEquals("WAL 14", "2 strips, cut")
    onNodeWithTag("board-offer-wal14").assertTextEquals("WAL 14 can give 1 strip.")
    tap("board-offer-use")
    onNodeWithTag("plan-piece-wal14").assertTextEquals("WAL 14", "1 strip")

    tap("plan-record-wal14")
    onNodeWithTag("cut-keep-0").assertTextEquals("WAL 14.2")
    onNodeWithTag("cut-strip-5").assertIsOn()
    onNodeWithTag("cut-strip-4").assertDoesNotExist()
    tap("cut-save")
    assertEquals(
      listOf("WAL 9", "WAL 14", "WAL 14.1", "WAL 14.2"),
      board.sizes().map { it.first },
    )
    assertEquals(
      listOf(setOf(5), emptySet()),
      board.rackNow().builds.single().cuts.map { it.spoiled },
    )
    onNodeWithTag("lumber-black-walnut-8").assertDoesNotExist()
  }

  @Test
  fun spoilingEveryStripPutsThemAllOnTheShoppingList() = recording { board ->
    tap("plan-record-wal14")
    onNodeWithTag("lumber-black-walnut-8").assertDoesNotExist()
    tap("cut-used-up")
    tap("cut-keep-0")
    for (id in 4..6) tap("cut-strip-$id")
    tap("cut-save")
    assertEquals(listOf("WAL 9"), board.sizes().map { it.first })
    onNodeWithTag("plan-piece-wal14-cut-1").assertTextEquals("WAL 14", "Cut")
    onNodeWithTag("lumber-black-walnut-8").assertExists()
    assertTrue(board.ready().plan.unplaced.map { it.id }.containsAll(listOf(4, 5, 6)))
  }
}

/** The labels the dialog shows are those that recording gives. */
@OptIn(ExperimentalTestApi::class)
class RecordedLabelsTest {
  private val wide = surfaced(inch(1, 5, 8), inch(4, 5, 16), inch(23))

  @Test
  fun theyAreTheOnesInTheSteps() =
    recording(long) { board ->
      tap("plan-piece-wal14")
      for (label in listOf("WAL 14.1", "WAL 14.2")) {
        onNodeWithText("$label on", substring = true).assertExists()
      }
      onNodeWithTag("plan-record-wal14").performScrollTo()
      tap("plan-record-wal14")
      onNodeWithTag("cut-keep-0").assertTextEquals("WAL 14.1")
      onNodeWithTag("cut-leftover-0-width").assertTextContains("4-5/16\"")
      onNodeWithTag("cut-keep-1").assertTextEquals("WAL 14.2")
      tap("cut-save")
      assertEquals(listOf("WAL 14.1" to wide, "WAL 14.2" to edge14), board.sizes().drop(1))
    }

  @Test
  fun theyMoveUpWhenOneIsUntickedAndOnWhenOneIsAdded() =
    recording(long) { board ->
      tap("plan-record-wal14")
      tap("cut-keep-0")
      onNodeWithTag("cut-keep-0").assertTextEquals("""Not kept: 1-5/8" × 4-5/16" × 23"""")
      onNodeWithTag("cut-keep-1").assertTextEquals("WAL 14.1")
      onNodeWithTag("cut-add-leftover").performScrollTo()
      tap("cut-add-leftover")
      onNodeWithTag("cut-label-2").assertTextEquals("WAL 14.2")
      onNodeWithTag("cut-leftover-2-length").enterText("5")
      tap("cut-save")
      val added = PlanLumber.wal14.size.copy(length = inch(5))
      assertEquals(listOf("WAL 14.1" to edge14, "WAL 14.2" to added), board.sizes().drop(1))
    }

  /** Another device can have cut the piece's number on before this is saved. */
  @Test
  fun theyFollowTheRack() =
    recording(long) { board ->
      tap("plan-record-wal14")
      val child = PlanLumber.wal14.label.child(1)
      val taken = PlanLumber.wal20.copy(id = "x", label = child)
      runOnIdle { board.rack.update { it.copy(pieces = it.pieces + taken) } }
      onNodeWithTag("cut-keep-0").assertTextEquals("WAL 14.2")
      onNodeWithTag("cut-keep-1").assertTextEquals("WAL 14.3")
      tap("cut-save")
      assertEquals(
        listOf(child.toString(), "WAL 14.2", "WAL 14.3"),
        board.sizes().drop(1).map { it.first },
      )
    }

  @Test
  fun metricSizesAreSavedExactly() =
    runDesktopComposeUiTest(1280, 1000) {
      val cut = assertNotNull(started.cutToRecord("wal14", ShopProfile()))
      val labels = assertNotNull(cut.labelsIn(started))
      var saved: RecordedCuts? = null
      setContent {
        PreviewHost {
          val metric = UnitFormatter(LengthUnit.MILLIMETRE, FractionPrecision.SIXTEENTH)
          CompositionLocalProvider(LocalUnitFormatter provides metric) {
            RecordCutsDialog(cut, labels, { saved = cut.form.recorded() }, onDismiss = {})
          }
        }
      }
      onNodeWithTag("cut-marked-length").assertTextContains("mm", substring = true)
      tap("cut-save")
      assertEquals(RecordedCuts(end14, listOf(edge14), stock = inch(2)), saved)
    }
}

/** Recording while the rack or the board changes. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
class RecordCutsMeanwhileTest {
  private fun closesAfter(change: (Rack) -> Rack) = recording { board ->
    tap("plan-record-wal14")
    onNodeWithTag("cut-save").assertExists()
    runOnIdle { board.rack.update(change) }
    waitForIdle()
    assertClosed()
    assertNull(board.lumber.finishing.recorder.recording.value)
  }

  @Test
  fun theDialogClosesWhenTheBoardLosesThePiece() = closesAfter {
    it.loseClaims("wal14", LostReason.CLAIMED_ELSEWHERE)
  }

  @Test
  fun theDialogClosesWhenThePieceHasAnotherSize() = closesAfter { rack ->
    fun shorter(piece: StockPiece) = piece.copy(size = piece.size.copy(length = inch(49)))
    rack.copy(pieces = rack.pieces.map { if (it.id == "wal14") shorter(it) else it })
  }

  /** The strips it would record are then not those that the board has the piece for. */
  @Test
  fun theDialogClosesWhenThePieceIsClaimedAnew() = closesAfter { rack ->
    val build = rack.builds.single()
    val anew = build.pieces.mapValues { (_, claim) -> claim.copy(claimedAtMillis = 9) }
    rack.copy(builds = listOf(build.copy(pieces = anew)))
  }

  @Test
  fun theDialogClosesWhenTheRackIsLocked() {
    val store = storeOf(started)
    boardTab(emptyList(), { PlannedBoard(a, store) }) { board ->
      tap("plan-record-wal14")
      onNodeWithTag("cut-save").assertExists()
      runOnIdle { store.changeOutside { rack = RackLoad.Newer } }
      waitForIdle()
      assertClosed()
      assertNull(board.lumber.finishing.recorder.recording.value)
    }
  }

  /** The owner may have sawn the piece before changing the design or the shop. */
  @Test
  fun aPieceOfAnEarlierPlanIsRecordedWithThatPlansStrips() = recording { board ->
    runOnIdle { board.profile.value = ShopProfile(kerf = inch(0, 7, 8)) }
    waitForIdle()
    onNodeWithTag("board-stale").assertExists()
    tap("plan-record-wal14")
    for (id in 4..6) onNodeWithTag("cut-strip-$id").assertIsOn()
    onNodeWithTag("cut-marked-length").enterText("26")
    tap("cut-save")
    assertEquals(listOf("wal14"), board.rackNow().builds.single().cuts.map { it.pieceId })
    assertEquals(setOf("wal9"), board.claimed())
  }

  @Test
  fun cancelRecordsNothing() = recording { board ->
    tap("plan-record-wal14")
    tap("cut-cancel")
    assertClosed()
    assertEquals(started, board.rackNow())
  }

  @Test
  fun aSecondPressRecordsNothingMore() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    try {
      val board = PlannedBoard(a, storeOf(started), newId = counting())
      val recorder = board.lumber.finishing.recorder
      recorder.open("wal14", "1")
      val (cut, labels) = board.shown()
      assertTrue(recorder.save(cut, labels))
      assertNull(recorder.recording.value)
      assertFalse(recorder.save(cut, labels))
      assertEquals(1, board.rackNow().builds.single().cuts.size)
      assertEquals(3, board.sizes().size)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun onlyThePieceThatIsShownIsRecorded() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    try {
      val board = PlannedBoard(a, storeOf(started), newId = counting())
      val recorder = board.lumber.finishing.recorder
      recorder.open("wal14", "1")
      val (cut, labels) = board.shown()
      recorder.close()
      assertFalse(recorder.save(cut, labels))
      recorder.open("wal9", "1")
      assertFalse(recorder.save(cut, labels))
      // Nor is a piece asked about for a board that doesn't hold it.
      assertFalse(recorder.open("wal14", "2"))
      assertNull(recorder.recording.value)
      assertEquals(started, board.rackNow())
    } finally {
      Dispatchers.resetMain()
    }
  }

  /** As in the moment before the dialog has closed. */
  @Test
  fun whatIsShownIsNotRecordedForAnotherClaim() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    try {
      val board = PlannedBoard(a, storeOf(started), newId = counting())
      board.lumber.finishing.recorder.open("wal14", "1")
      val build = started.builds.single()
      val anew = build.pieces.mapValues { (_, claim) -> claim.copy(claimedAtMillis = 9) }
      board.rack.update { it.copy(builds = listOf(build.copy(pieces = anew))) }
      assertFalse(board.saveShown())
      assertEquals(2, board.claimed().size)
    } finally {
      Dispatchers.resetMain()
    }
  }
}

/** The window closes right after the cuts are recorded. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecordedOnDiskTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun recordedCutsAreSavedBeforeTheWindowCloses() = runTest {
    val inner = storeOf(started)
    val slow =
      object : RackStore by inner {
        override suspend fun saveRack(rack: Rack, basedOn: Rack?): Rack {
          delay(100)
          return inner.saveRack(rack, basedOn)
        }
      }
    val board = PlannedBoard(a, slow, newId = counting())
    val controller = AppController()
    controller.finishBeforeClosing(board.rack::flush)
    board.lumber.finishing.recorder.open("wal14", "1")
    assertTrue(board.saveShown())
    controller.prepareToClose(null)
    assertEquals(1, inner.savedRacks.last().builds.single().cuts.size)
  }
}
