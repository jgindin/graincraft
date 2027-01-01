package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.stock.CutListPlan
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.fits
import com.gindin.graincraft.core.stock.start
import com.gindin.graincraft.core.stock.usable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.yield

/**
 * What the Start dialog shows.
 *
 * @property pieces those that could give a strip and that no board holds.
 * @property without the ids of the pieces the owner leaves out, for which [plan] is made.
 * @property plan what the others give and what is left to buy. Until it is [finished] it is the
 *   plan from before the last change, or null.
 * @property trying the piece being tried, once that takes long enough to say so.
 */
internal class StartPlan(
  val compiled: CompiledDesign,
  val pieces: List<StockPiece>,
  val without: Set<String>,
  val plan: CutListPlan?,
  val finished: Boolean,
  val trying: PieceLabel? = null,
) {
  /** How many strips a piece gives, or null while that isn't known. */
  fun gives(pieceId: String): Int? = plan?.let { known ->
    known.plan.pieces.filter { it.piece.id == pieceId }.sumOf { it.gives.size }
  }
}

/**
 * Starting a board: the pieces it may take, and the plan they make. The plan is the one that is
 * claimed, so it is made again at every change, and the change before is then forgotten. It is kept
 * with the board so that turning a phone doesn't close the dialog.
 */
@OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
internal class StartBoard(
  private val rack: SharedRack,
  private val boards: Flow<Board?>,
  private val planner: LumberPlanner,
  compute: CoroutineDispatcher,
  scope: CoroutineScope,
) {
  private val leftOut = MutableStateFlow<Set<String>?>(null)

  /** The pieces to leave out as the owner last said, or null while the dialog is closed. */
  val without: StateFlow<Set<String>?> = leftOut.asStateFlow()

  /** Null while the dialog is closed, and for the moment until it is known what it shows. */
  val shown: StateFlow<StartPlan?> =
    leftOut
      .flatMapLatest { without ->
        if (without == null) flowOf(null)
        else boards.flatMapLatest { board -> planning(board, without) }
      }
      .flowOn(compute)
      .stateIn(scope, SharingStarted.Eagerly, null)

  fun open() {
    leftOut.value = emptySet()
  }

  fun dismiss() {
    leftOut.value = null
  }

  fun use(pieceId: String, use: Boolean) {
    leftOut.value = leftOut.value?.let { if (use) it - pieceId else it + pieceId }
  }

  /** Starts the board as [BoardLumber.start] says, and then closes the dialog. */
  fun start(without: Set<String>): Boolean {
    val ready = shown.value?.takeIf { it.finished && it.without == without }
    val plan = ready?.plan
    if (ready == null || plan == null || leftOut.value != without) return false
    val started = rack.update {
      it.start(rack.newId(), ready.compiled.design, plan.plan, rack.now())
    }
    if (started) dismiss()
    return started
  }

  private fun planning(board: Board?, without: Set<String>): Flow<StartPlan?> = channelFlow {
    yield()
    if (board == null || board.build != null) {
      // It can't be built now, or was started on another device. Nothing is left to ask.
      dismiss()
      send(null)
      return@channelFlow
    }
    val pieces =
      board.unclaimed.filter { piece ->
        val size = piece.size.usable(board.profile)
        board.strips.any { it.woodId == piece.woodId && it.fits(size) }
      }
    val before = shown.value?.takeIf { it.compiled === board.compiled }?.plan
    send(StartPlan(board.compiled, pieces, without, before, finished = false))
    val plan =
      sayingWhatIsTried({
        send(StartPlan(board.compiled, pieces, without, null, finished = false, it))
      }) { trying ->
        val used = board.unclaimed.filter { it.id !in without }
        planner.plan(board.strips, used, board.profile, trying)
      }
    send(StartPlan(board.compiled, pieces, without, plan, finished = true))
  }
}
