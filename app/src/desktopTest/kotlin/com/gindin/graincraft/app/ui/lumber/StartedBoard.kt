package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.start
import com.gindin.graincraft.core.stock.stripsOf
import com.gindin.graincraft.core.stock.unclaimed
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Starts the board as its dialog does once the pieces [ids] are unticked. */
internal fun PlannedBoard.startWithout(vararg ids: String) {
  lumber.starting.open()
  ids.forEach { lumber.starting.use(it, false) }
  assertTrue(lumber.start(ids.toSet()))
}

internal fun PlannedBoard.rackNow(): Rack = assertIs<RackLoad.Ready>(rack.load.value).rack

/** The ids of the pieces any board holds. */
internal fun PlannedBoard.claimed(): Set<String> = rackNow().claims().keys

internal val BoardLumberState.cutFrom: List<Pair<String, Int>>
  get() = plan.pieces.map { it.piece.id to it.gives.size }

/** Example A under another name, which wants the same lumber. */
internal val walnutEndGrain = PreviewExamples.a.copy(id = "other", name = "Walnut end grain")

/** [design]'s board started from what no board holds in this rack. */
internal fun Rack.started(design: BoardDesign, id: String, at: Long = 5): Rack {
  val strips = stripsOf(PreviewExamples.compile(design).cutList)
  return start(id, design, planLumber(strips, unclaimed(), ShopProfile()), at)
}

internal fun storeOf(rack: Rack) = FakeWorkspaceStore(rack = RackLoad.Ready(rack))

/**
 * Shows [board]'s Lumber tab with what can be done about it, once its lumber is known.
 *
 * @param planning lets a board plan that waits for the test to say so.
 */
@OptIn(ExperimentalTestApi::class)
internal fun boardTab(
  pieces: List<StockPiece>,
  board: () -> PlannedBoard = {
    PlannedBoard(PreviewExamples.compile(PreviewExamples.a), storeWith(pieces))
  },
  planning: () -> Unit = {},
  check: ComposeUiTest.(PlannedBoard) -> Unit,
) =
  runDesktopComposeUiTest(1600, 1200) {
    val shown = board()
    awaitUntil {
      planning()
      shown.lumber.state.value != null
    }
    val compiled = checkNotNull(shown.lumber.state.value).compiled
    setContent {
      val lumber by shown.lumber.state.collectAsState()
      LumberTabHost(compiled, lumber, board = shown.lumber)
    }
    waitForIdle()
    check(shown)
  }
