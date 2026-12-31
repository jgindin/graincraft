package com.gindin.graincraft.app.ui.lumber

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.RackStore
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.stockPiece
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.app.ui.editor.LumberTab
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow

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

  val w = listOf(wal14, wal9)
}

internal fun storeWith(pieces: List<StockPiece>) =
  FakeWorkspaceStore(rack = RackLoad.Ready(Rack(pieces)))

/** The lumber of [compiled] planned at once from [store]'s rack, as the app plans it. */
internal fun lumberFor(
  compiled: CompiledDesign,
  store: RackStore,
  profile: ShopProfile = ShopProfile(),
): BoardLumberState? =
  BoardLumber(
      sharedRack(store),
      MutableStateFlow(compiled),
      MutableStateFlow(profile),
      Dispatchers.Unconfined,
      CoroutineScope(Dispatchers.Unconfined + Job()),
    )
    .state
    .value

/**
 * Opens [piece] and scrolls its diagram to the end the strips are cut from, which a long board has
 * out of sight.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.showCuts(piece: StockPiece) {
  onNodeWithTag("plan-piece-${piece.id}").performClick()
  waitForIdle()
  onNode(
      hasAnyChild(hasTestTag("diagram-canvas")) and
        keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange),
    )
    .performSemanticsAction(SemanticsActions.ScrollBy) { check(it(Float.MAX_VALUE, 0f)) }
  waitForIdle()
}

/** The Lumber tab of [compiled] as the results pane holds it, with every piece closed at first. */
@Composable
internal fun LumberTabHost(compiled: CompiledDesign, lumber: BoardLumberState?) {
  val open = remember { mutableStateOf(emptySet<String>()) }
  PreviewHost { LumberTab(compiled, PreviewExamples.woods, lumber, open, Modifier.fillMaxSize()) }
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
