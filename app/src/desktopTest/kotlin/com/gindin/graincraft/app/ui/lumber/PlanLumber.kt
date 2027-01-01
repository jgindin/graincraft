package com.gindin.graincraft.app.ui.lumber

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.RackStore
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.stockPiece
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.app.ui.diagram.LocalDiagramDispatcher
import com.gindin.graincraft.app.ui.editor.LumberTab
import com.gindin.graincraft.app.ui.editor.inchFormatter
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewHost
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.units.Nominal
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

private const val WAIT_MILLIS = 10_000L

/** The lumber of the phase 2d design's examples W and Y, which plan example A. */
object PlanLumber {
  val wal14 =
    stockPiece(
      "wal14",
      "WAL 14",
      "black-walnut",
      PieceSize(PieceThickness.Rough(Nominal.EIGHT_QUARTER), inch(6, 1, 4), inch(50)),
      "top rack",
    )
  val wal9 =
    stockPiece(
      "wal9",
      "WAL 9",
      "black-walnut",
      surfaced(inch(1, 3, 4), inch(1, 3, 4), inch(24)),
      "bin 2",
    )
  val wal20 =
    stockPiece("wal20", "WAL 20", "black-walnut", surfaced(inch(1, 3, 4), inch(6), inch(22)))

  /** Maple too short for example A's strips. */
  val map1 = stockPiece("map1", "MAP 1", "hard-maple", surfaced(inch(1, 3, 4), inch(6), inch(20)))

  /** Maple enough for all of example A's. */
  val map2 = stockPiece("map2", "MAP 2", "hard-maple", surfaced(inch(1, 3, 4), inch(8), inch(60)))

  /** Red oak enough for all of a board of oak and maple. */
  val oak1 = stockPiece("oak1", "OAK 1", "red-oak", surfaced(inch(1, 3, 4), inch(8), inch(60)))

  val w = listOf(wal14, wal9)
}

internal fun storeWith(pieces: List<StockPiece>) =
  FakeWorkspaceStore(rack = RackLoad.Ready(Rack(pieces)))

/**
 * The lumber of [compiled] planned from [store]'s rack, as the app plans it. It waits for the plan,
 * because the rack loads on the main thread and a test runs on another.
 */
internal fun lumberFor(
  compiled: CompiledDesign,
  store: RackStore,
  profile: ShopProfile = ShopProfile(),
): BoardLumberState = runBlocking {
  val scope = CoroutineScope(Dispatchers.Unconfined + Job())
  val lumber =
    BoardLumber(
      sharedRack(store),
      MutableStateFlow(compiled),
      MutableStateFlow(profile),
      MutableStateFlow(PreviewExamples.woods),
      MutableStateFlow(inchFormatter),
      Dispatchers.Unconfined,
      scope,
    )
  withTimeout(WAIT_MILLIS) { lumber.state.filterIsInstance<BoardLumberState>().first() }
    .also { scope.cancel() }
}

/** Opens [piece], and moves the pointer off its row, which would otherwise look hovered over. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.showCuts(piece: StockPiece) {
  onNodeWithTag("plan-piece-${piece.id}").performClick().performMouseInput {
    moveTo(Offset(-4f, -4f))
  }
  waitForIdle()
}

/**
 * The Lumber tab of [compiled] as the results pane holds it, with every piece closed at first.
 *
 * @param dispatcher where the cuts are worked out.
 * @param board what the tab can do with the board.
 */
@Composable
internal fun LumberTabHost(
  compiled: CompiledDesign,
  lumber: LumberOfBoard?,
  dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
  board: BoardLumber? = null,
) {
  val open = remember { mutableStateOf(emptySet<String>()) }
  PreviewHost {
    CompositionLocalProvider(LocalDiagramDispatcher provides dispatcher) {
      LumberTab(
        compiled,
        PreviewExamples.woods,
        lumber,
        OpenPieces(open),
        board,
        Modifier.fillMaxSize(),
      )
      board?.let { StartBoardDialog(it, PreviewExamples.woods) }
    }
  }
}

/** Shows [compiled]'s tab over a rack of [pieces], or with no plan for null. */
@OptIn(ExperimentalTestApi::class)
internal fun lumberTab(
  compiled: CompiledDesign,
  pieces: List<StockPiece>?,
  check: ComposeUiTest.() -> Unit,
) =
  runDesktopComposeUiTest(1600, 1200) {
    val lumber = pieces?.let { lumberFor(compiled, storeWith(it)) }
    setContent { LumberTabHost(compiled, lumber) }
    waitForIdle()
    check()
  }
