package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.app.testutil.enterText
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.openWood
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.rack.RackScreen
import com.gindin.graincraft.app.ui.rack.RackUiState
import com.gindin.graincraft.app.ui.rack.rackViewModel
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler

/** Recording from a board's Lumber tab and from the Lumber screen, which ask the same. */
@OptIn(ExperimentalTestApi::class)
abstract class RecordingScreens {
  protected val started = Rack(PlanLumber.w).started(PreviewExamples.a, "1")
  private var round by mutableStateOf(0)

  /** Android builds the activity's content afresh when the phone turns dark, say. */
  protected fun ComposeUiTest.rebuild() {
    runOnIdle { round++ }
    waitForIdle()
  }

  protected fun onTab(
    rack: Rack = started,
    profile: ShopProfile = ShopProfile(),
    check: ComposeUiTest.(SharedRack) -> Unit,
  ) =
    runDesktopComposeUiTest(1600, 1200) {
      val a = PreviewExamples.compile(PreviewExamples.a)
      val board = PlannedBoard(a, storeOf(rack), newId = ids())
      board.profile.value = profile
      show {
        val lumber by board.lumber.state.collectAsState()
        LumberTabHost(a, lumber, board = board.lumber)
      }
      awaitUntil { board.lumber.state.value is BoardLumberState }
      waitForIdle()
      check(board.rack)
    }

  /** @param time holds back what the screen works out, once the dialog is open. */
  protected fun onLumber(
    rack: Rack = started,
    profile: ShopProfile = ShopProfile(),
    time: TestCoroutineScheduler? = null,
    check: ComposeUiTest.(SharedRack) -> Unit,
  ) =
    runDesktopComposeUiTest(1600, 1200) {
      val shared = sharedRack(storeOf(rack), ids())
      val compute: CoroutineDispatcher =
        time?.let { StandardTestDispatcher(it) } ?: Dispatchers.Unconfined
      val viewModel = rackViewModel(shared, MutableStateFlow(profile), compute)
      show { GrainCraftTheme(false) { RackScreen(viewModel) } }
      awaitUntil {
        time?.advanceUntilIdle()
        viewModel.state.value is RackUiState.Ready
      }
      openWood("black-walnut")
      check(shared)
    }

  protected fun ComposeUiTest.openOnLumber() {
    tap("rack-row-WAL_14")
    tap("piece-cut")
  }

  private fun ComposeUiTest.show(content: @Composable () -> Unit) = setContent {
    key(round) { content() }
  }

  private fun ids(): () -> String {
    var n = 0
    return { "new-${++n}" }
  }

  protected fun SharedRack.rackNow(): Rack = assertIs<RackLoad.Ready>(load.value).rack

  protected fun SharedRack.labels() = rackNow().inRack().map { it.label.toString() }
}

/** What the dialog shows is what is saved, or nothing is. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
class ShownLabelsTest : RecordingScreens() {
  private val wal30 = PieceLabel("WAL", listOf(30))

  private fun Rack.relabelled() =
    copy(pieces = pieces.map { if (it.id == "wal14") it.copy(label = wal30) else it })

  /** Another device has cut the piece's next number. */
  private fun Rack.withChild() =
    copy(pieces = pieces + PlanLumber.wal20.copy(id = "x", label = PlanLumber.wal14.label.child(1)))

  private fun ComposeUiTest.followsTheLabel(rack: SharedRack) {
    onNodeWithTag("cut-marked-length").enterText("26")
    runOnIdle { rack.update { it.relabelled() } }
    waitForIdle()
    onNodeWithText("Record cuts of WAL 30").assertExists()
    onNodeWithText("The end left over, WAL 30").assertExists()
    onNodeWithText("What is left of WAL 30", substring = true).assertExists()
    onNodeWithTag("cut-keep-0").assertTextEquals("WAL 30.1")
    onNodeWithTag("cut-marked-length").assertTextContains("26\"")
    tap("cut-save")
    onNodeWithTag("cut-save").assertDoesNotExist()
    assertEquals(listOf("WAL 9", "WAL 30", "WAL 30.1"), rack.labels())
  }

  /** Pressed in the moment before the dialog shows what has changed. */
  private fun ComposeUiTest.isNotSavedUnder(rack: SharedRack, change: (Rack) -> Rack) {
    tap("cut-strip-5")
    val node = onNodeWithTag("cut-save").fetchSemanticsNode()
    val press = checkNotNull(node.config[SemanticsActions.OnClick].action)
    runOnIdle {
      rack.update(change)
      press()
    }
    waitForIdle()
    assertEquals(emptyList(), rack.rackNow().builds.single().cuts)
    onNodeWithTag("cut-strip-5").assertIsOff()
  }

  @Test
  fun theTabFollowsThePiecesLabel() = onTab { rack ->
    tap("plan-record-wal14")
    followsTheLabel(rack)
  }

  /** The list is still being worked out when the cuts are saved. */
  @Test
  fun theLumberScreenFollowsThePiecesLabelAtOnce() {
    onLumber(time = TestCoroutineScheduler()) { rack ->
      openOnLumber()
      followsTheLabel(rack)
    }
  }

  @Test
  fun theTabSavesNoOtherLabelsThanItShows() = onTab { rack ->
    tap("plan-record-wal14")
    isNotSavedUnder(rack) { it.withChild() }
    onNodeWithTag("cut-keep-0").assertTextEquals("WAL 14.2")
    tap("cut-save")
    assertEquals(setOf(5), rack.rackNow().builds.single().cuts.single().spoiled)
    assertEquals(listOf("WAL 9", "WAL 14", "WAL 14.1", "WAL 14.2"), rack.labels())
  }

  @Test
  fun theLumberScreenSavesNoOtherLabelsThanItShows() = onLumber { rack ->
    openOnLumber()
    isNotSavedUnder(rack) { it.relabelled() }
    onNodeWithTag("cut-keep-0").assertTextEquals("WAL 30.1")
    tap("cut-save")
    assertEquals(listOf("WAL 9", "WAL 30", "WAL 30.1"), rack.labels())
  }

  /** With nothing else left of it, only the piece's own label can be wrong. */
  @Test
  fun thePiecesOwnLabelIsCheckedToo() = onTab { rack ->
    tap("plan-record-wal14")
    tap("cut-keep-0")
    isNotSavedUnder(rack) { it.relabelled() }
    onNodeWithText("Record cuts of WAL 30").assertExists()
  }
}

/** What the owner has entered is there until the dialog closes. */
@OptIn(ExperimentalTestApi::class)
class RecordCutsKeptTest : RecordingScreens() {
  private fun ComposeUiTest.keepsWhatWasEntered(open: ComposeUiTest.() -> Unit) {
    open()
    tap("cut-strip-5")
    onNodeWithTag("cut-marked-length").enterText("26")
    tap("cut-keep-0")
    onNodeWithTag("cut-add-leftover").performScrollTo()
    tap("cut-add-leftover")
    onNodeWithTag("cut-leftover-1-length").enterText("5")
    rebuild()
    onNodeWithTag("cut-strip-5").assertIsOff()
    onNodeWithTag("cut-strip-4").assertIsOn()
    onNodeWithTag("cut-marked-length").assertTextContains("26\"")
    onNodeWithTag("cut-keep-0").assertIsOff()
    onNodeWithTag("cut-leftover-1-length").assertTextContains("5\"")

    tap("cut-cancel")
    onNodeWithTag("cut-save").assertDoesNotExist()
  }

  private fun ComposeUiTest.startsFromThePlan() {
    onNodeWithTag("cut-strip-5").assertIsOn()
    onNodeWithTag("cut-marked-length").assertTextContains("26-7/8\"")
    onNodeWithTag("cut-keep-0").assertIsOn()
    onNodeWithTag("cut-label-1").assertDoesNotExist()
  }

  @Test
  fun onTheTab() = onTab {
    keepsWhatWasEntered { tap("plan-record-wal14") }
    tap("plan-record-wal14")
    startsFromThePlan()
  }

  @Test
  fun onTheLumberScreen() = onLumber {
    keepsWhatWasEntered { openOnLumber() }
    openWood("black-walnut")
    openOnLumber()
    startsFromThePlan()
  }

  @Test
  fun thePiecesLeftOutOfAStart() =
    onTab(Rack(PlanLumber.w)) {
      tap("board-start")
      tap("start-piece-wal9")
      rebuild()
      onNodeWithTag("start-piece-wal9").assertIsOff()
      onNodeWithTag("start-piece-wal14").assertIsOn()
    }
}

/** A shop may surface rough lumber thicker than its name says, and plan offcuts as thick. */
@OptIn(ExperimentalTestApi::class)
class ThickLumberTest : RecordingScreens() {
  private val thick = inch(2, 1, 8)
  private val profile =
    ShopProfile().let {
      it.copy(surfacedThickness = it.surfacedThickness + (Nominal.EIGHT_QUARTER to thick))
    }

  private fun ComposeUiTest.savesAThickOffcut(rack: SharedRack) {
    onNodeWithTag("cut-leftover-0-thickness").enterText("2-1/8")
    tap("cut-save")
    onNodeWithTag("cut-save").assertDoesNotExist()
    val offcut = rack.rackNow().pieces.single { it.label.toString() == "WAL 14.1" }
    assertEquals(surfaced(thick, inch(1, 1, 8), inch(23)), offcut.size)
  }

  @Test
  fun onTheTab() =
    onTab(profile = profile) { rack ->
      tap("plan-record-wal14")
      savesAThickOffcut(rack)
    }

  @Test
  fun onTheLumberScreen() =
    onLumber(profile = profile) { rack ->
      openOnLumber()
      savesAThickOffcut(rack)
    }

  @Test
  fun cutFromAPieceNoBoardHolds() =
    onLumber(Rack(PlanLumber.w), profile) { rack ->
      openOnLumber()
      tap("cut-add-leftover")
      tap("cut-leftover-0-surfaced")
      onNodeWithTag("cut-leftover-0-width").enterText("1-1/8")
      onNodeWithTag("cut-leftover-0-length").enterText("23")
      savesAThickOffcut(rack)
    }
}

/** The ticks are pressed with a finger, in the shop. */
@OptIn(ExperimentalTestApi::class)
class TickHeightTest : RecordingScreens() {
  @Test
  fun everyTickIsHighEnough() = onTab { rack ->
    tap("plan-record-wal14")
    for (tag in listOf("cut-used-up", "cut-keep-0", "cut-strip-4")) {
      onNodeWithTag(tag).assertHeightIsAtLeast(48.dp)
    }
    assertEquals(setOf("wal9", "wal14"), rack.rackNow().claims().keys)
  }
}
