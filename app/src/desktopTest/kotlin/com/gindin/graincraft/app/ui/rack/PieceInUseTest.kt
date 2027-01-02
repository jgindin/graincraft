package com.gindin.graincraft.app.ui.rack

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.App
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.openWood
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.started
import com.gindin.graincraft.app.ui.lumber.storeOf
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.app.viewer.PHONE
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.app.viewer.viewer
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.recordCuts
import com.gindin.graincraft.core.stock.stop
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** The Lumber screen for pieces that a board in progress holds. */
@OptIn(ExperimentalTestApi::class)
class PieceInUseTest {
  @Test
  fun aHeldPieceSaysWhatFor() = lumber {
    onNodeWithTag("rack-row-WAL_14")
      .assertTextContains("In use for Walnut end grain", substring = true)
    tap("rack-row-WAL_14")
    onNodeWithTag("piece-in-use").assertTextEquals("In use for Walnut end grain")
    onNodeWithTag("piece-cut").assertIsEnabled()
    onNodeWithTag("piece-edit").assertIsEnabled()
  }

  @Test
  fun cutRecordsTheCutsOfTheBoardThatHoldsThePiece() = lumber { platform ->
    tap("rack-row-WAL_14")
    tap("piece-cut")
    onNodeWithText("Record cuts of WAL 14").assertExists()
    onNodeWithTag("cut-keep-0").assertTextEquals("WAL 14.1")
    tap("cut-strip-5")
    tap("cut-save")
    onNodeWithTag("cut-save").assertDoesNotExist()
    assertEquals(setOf("wal9"), platform.rack().claims().keys)
    val cut = platform.rack().builds.single().cuts.single()
    assertEquals("wal14" to setOf(5), cut.pieceId to cut.spoiled)
    onNodeWithTag("rack-row-WAL_14.1").assertExists()
    // What is left is free, and is cut as any other piece.
    tap("rack-row-WAL_14")
    onNodeWithTag("piece-in-use").assertDoesNotExist()
    tap("piece-cut")
    onNodeWithText("Cut WAL 14").assertExists()
  }

  /** Its record says what it was to give, without the design. */
  @Test
  fun theCutsOfABoardWhoseDesignIsGoneAreRecorded() =
    lumber(platform(saved = false)) { platform ->
      tap("rack-row-WAL_9")
      tap("piece-cut")
      tap("cut-save")
      assertEquals(setOf("wal14"), platform.rack().claims().keys)
      assertEquals(1, platform.rack().builds.single().cuts.size)
    }

  @Test
  fun releaseFreesThePiece() = lumber { platform ->
    tap("rack-row-WAL_14")
    tap("piece-release")
    assertEquals(setOf("wal9"), platform.rack().claims().keys)
    assertEquals(LostReason.RELEASED, platform.claim("wal14").lost)
    onNodeWithTag("piece-in-use").assertDoesNotExist()
    onNodeWithTag("piece-cut").assertIsEnabled()
  }

  @Test
  fun openBoardOpensTheDesign() = lumber {
    tap("rack-row-WAL_14")
    tap("piece-open-board")
    awaitTag("editor-name")
    onNodeWithTag("editor-name").assertTextContains("Walnut end grain", substring = true)
  }

  @Test
  fun openBoardOpensTheDesignOnThePhone() =
    viewer(PHONE, platform()) {
      tap("nav-lumber")
      openWood("black-walnut")
      tap("rack-row-WAL_14")
      tap("piece-open-board")
      awaitTag("tab-lumber")
      onNodeWithText("Walnut end grain").assertExists()
    }

  /** Its design was deleted on another device, which left the board. */
  @Test
  fun aBoardWhoseDesignIsGoneHasNothingToOpen() =
    lumber(platform(saved = false)) {
      tap("rack-row-WAL_14")
      onNodeWithTag("piece-in-use").assertTextEquals("In use for Walnut end grain")
      onNodeWithTag("piece-open-board").assertDoesNotExist()
      onNodeWithTag("piece-release").assertExists()
    }

  @Test
  fun aRenamedBoardGoesByItsNewName() {
    val platform = platform()
    platform.store.designs["end"] = design.copy(name = "For Anna")
    lumber(platform) {
      onNodeWithTag("rack-row-WAL_14").assertTextContains("In use for For Anna", substring = true)
    }
  }
}

/** Reviewing pieces that a board holds. The view model has its rows at once. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
class HeldPieceReviewTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  /** A piece too short to keep is still no waste while a board is made from it. */
  @Test
  fun reviewLeavesOutWhatABoardHolds() {
    val short = PlanLumber.wal9.let { it.copy(size = it.size.copy(length = inch(10))) }
    val rack = held.copy(pieces = held.pieces.map { if (it.id == short.id) short else it })
    assertEquals(
      listOf("wal9"),
      rackViewModel(storeOf(rack.stop("1"))).ready().review.map { it.piece.id },
    )
    assertEquals(emptyList(), rackViewModel(storeOf(rack)).ready().review.map { it.piece.id })
  }

  /** A sync can give the piece to a board just before the press. */
  @Test
  fun removingAPieceInReviewReleasesItToo() =
    runDesktopComposeUiTest(1280, 1000) {
      val rows = rackViewModel(storeOf(Rack(PlanLumber.w))).ready().rows
      var rack = held
      setContent {
        GrainCraftTheme(false) {
          ReviewDialog(rows, RackChanges({ rack = it(rack) }, { 9 }, { "new" }), onDismiss = {})
        }
      }
      tap("review-remove-WAL_14")
      assertEquals(setOf("wal9"), rack.claims().keys)
      assertEquals(LostReason.REMOVED, rack.builds.single().pieces.getValue("wal14").lost)
    }

  /** Another device starts a board with the piece while its cut is being written down here. */
  @Test
  fun aCutIsClosedWhenABoardTakesThePiece() =
    lumber(platform(Rack(PlanLumber.w))) { platform ->
      tap("rack-row-WAL_14")
      tap("piece-cut")
      onNodeWithTag("cut-save").assertExists()
      platform.store.changeOutside { rack = RackLoad.Ready(held) }
      waitUntil { onAllNodesWithTag("cut-save").fetchSemanticsNodes().isEmpty() }
    }

  @Test
  fun aPieceCutOnTwoDevicesAsksForItsLeftoversToBeChecked() {
    val twice = PlanLumber.w.map { if (it.id == "wal14") it.copy(checkLeftovers = true) else it }
    lumber(platform(Rack(twice))) { platform ->
      onNodeWithTag("rack-row-WAL_14").assertTextContains(CHECK, substring = true)
      onNodeWithTag("rack-row-WAL_9").assertExists()
      onNodeWithTag("rack-leftovers-checked-WAL_9").assertDoesNotExist()
      tap("rack-row-WAL_14")
      onNodeWithTag("piece-leftovers-checked").assertExists()
      tap("piece-close")
      tap("rack-leftovers-checked-WAL_14")
      onNodeWithText(CHECK, substring = true).assertDoesNotExist()
      assertEquals(false, platform.rack().pieces.single { it.id == "wal14" }.checkLeftovers)
    }
  }
}

/** Stopping a board from a piece it holds, when its design is gone. */
@OptIn(ExperimentalTestApi::class)
class StopFromPieceTest {
  /** Nothing else can: there is no design to open, whose tab has Stop. */
  @Test
  fun aBoardWhoseDesignIsGoneIsStoppedFromItsPiece() =
    lumber(platform(saved = false)) { platform -> stopsAfterAsking(platform) }

  @Test
  fun aBoardWhoseDesignIsGoneIsStoppedOnThePhoneToo() {
    val platform = platform(saved = false)
    viewer(PHONE, platform) {
      tap("nav-lumber")
      openWood("black-walnut")
      stopsAfterAsking(platform)
    }
  }

  private fun ComposeUiTest.stopsAfterAsking(platform: FakePlatform) {
    tap("rack-row-WAL_14")
    onNodeWithTag("piece-stop-board").assertTextEquals("Stop")
    tap("piece-stop-board")
    onNodeWithText("Stop Walnut end grain?").assertExists()
    onNodeWithText("Its lumber is released. Pieces already cut stay cut.").assertExists()
    tap("board-stop-cancel")
    assertEquals(setOf("wal9", "wal14"), platform.rack().claims().keys)

    tap("piece-stop-board")
    tap("board-stop-confirm")
    assertEquals(emptyList(), platform.rack().builds)
    onNodeWithTag("piece-in-use").assertDoesNotExist()
    onNodeWithTag("board-stop-confirm").assertDoesNotExist()
  }

  @Test
  fun stoppingFromThePieceSaysThatStripsAlreadyCutWontCount() {
    val cut = held.recordCuts("1", "wal14", RecordedCuts(PlanLumber.wal14.size), { "cut" }, 20)
    lumber(platform(cut, saved = false)) { _ ->
      tap("rack-row-WAL_9")
      tap("piece-stop-board")
      onNodeWithText(
          "Its lumber is released. Pieces already cut stay cut. Strips already cut won't be " +
            "counted if you start it again.",
        )
        .assertExists()
    }
  }

  /** A design only in the trash, or not synced yet, comes back to its board. */
  @Test
  fun aBoardWhoseDesignComesBackCanBeOpenedAgain() =
    lumber(platform(saved = false)) { platform ->
      tap("rack-row-WAL_14")
      platform.store.changeOutside { designs["end"] = design }
      awaitTag("piece-open-board")
      onNodeWithTag("piece-stop-board").assertDoesNotExist()
      assertEquals(held, platform.rack())
    }
}

/** Changing pieces that a board holds, or that two devices cut. */
@OptIn(ExperimentalTestApi::class)
class HeldPieceChangesTest {
  @Test
  fun removingAHeldPieceSaysSoAndReleasesIt() = lumber { platform ->
    tap("rack-row-WAL_14")
    tap("piece-remove")
    onNodeWithTag("remove-in-use")
      .assertTextEquals(
        "It is in use for Walnut end grain, which will need its strips from other lumber.",
      )
    tap("remove-confirm")
    assertEquals(LostReason.REMOVED, platform.claim("wal14").lost)
    assertEquals(setOf("wal9"), platform.rack().claims().keys)
    assertNotNull(platform.rack().pieces.single { it.id == "wal14" }.removed)
  }

  @Test
  fun removingAFreePieceSaysNothingOfBoards() =
    lumber(platform(Rack(PlanLumber.w))) {
      tap("rack-row-WAL_14")
      tap("piece-remove")
      onNodeWithTag("remove-in-use").assertDoesNotExist()
    }

  @Test
  fun aPieceEditedTooSmallIsLostToItsBoard() = lumber { platform ->
    fun edit(length: String) {
      tap("rack-row-WAL_14")
      tap("piece-edit")
      onNodeWithTag("piece-length").performTextReplacement(length)
      tap("piece-save")
    }
    edit("48")
    assertEquals(setOf("wal9", "wal14"), platform.rack().claims().keys)
    edit("12")
    assertEquals(LostReason.CHANGED, platform.claim("wal14").lost)
  }

  @Test
  fun checkedIsInTheDetailsToo() {
    val twice = PlanLumber.w.map { it.copy(checkLeftovers = true) }
    lumber(platform(Rack(twice))) { platform ->
      tap("rack-row-WAL_14")
      tap("piece-leftovers-checked")
      onNodeWithTag("piece-leftovers-checked").assertDoesNotExist()
      assertEquals(
        listOf("wal14"),
        platform.rack().pieces.filter { !it.checkLeftovers }.map { it.id },
      )
    }
  }
}

private const val CHECK = "Cut on two devices. Check its leftovers."

private val design = PreviewExamples.a.copy(id = "end", name = "Walnut end grain")

private val held = Rack(PlanLumber.w).started(design, "1")

private fun platform(rack: Rack = held, saved: Boolean = true) =
  FakePlatform(storeOf(rack)).apply { if (saved) store.designs["end"] = design }

@OptIn(ExperimentalTestApi::class)
private fun lumber(
  platform: FakePlatform = platform(),
  check: ComposeUiTest.(FakePlatform) -> Unit,
) =
  runDesktopComposeUiTest(1280, 1000) {
    setContent { App(platform.graph) }
    tap("rail-lumber")
    openWood("black-walnut")
    check(platform)
  }

private fun FakePlatform.rack() = (store.rack as RackLoad.Ready).rack

private fun FakePlatform.claim(id: String) =
  assertNotNull(rack().builds.single().pieces[id], "$id's claim")
