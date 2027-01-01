package com.gindin.graincraft.app.ui.lumber

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.guide.withLumber
import com.gindin.graincraft.core.packet.PacketLumber
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LabelledLeftovers
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.Shopping
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.stock.leftoversOf
import com.gindin.graincraft.core.stock.stripsOf
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

/**
 * What is known of how a board comes from the owner's lumber: that it is being planned, or the
 * finished plan. Nothing of a plan shows before it is finished, so nobody cuts from one that is
 * about to change.
 */
sealed interface LumberOfBoard {
  /** The very design this is for. */
  val compiled: CompiledDesign

  /** The pieces the plan can use: those in the rack. */
  val pieces: List<StockPiece>
}

/**
 * The board is being planned.
 *
 * @property trying the label of the piece being tried, or null while the plan hasn't taken long
 *   enough to say so.
 */
class CheckingLumber(
  override val compiled: CompiledDesign,
  override val pieces: List<StockPiece>,
  val trying: PieceLabel?,
) : LumberOfBoard

/**
 * What to show beside [compiled]. An edit shows a moment before its planning starts, and is then
 * being planned as well. It is null when there is no lumber to plan from.
 */
internal fun LumberOfBoard?.beside(compiled: CompiledDesign): LumberOfBoard? =
  when {
    this == null || pieces.isEmpty() -> null
    this.compiled === compiled -> this
    else -> CheckingLumber(compiled, pieces, null)
  }

/**
 * How a design's strips come from the owner's lumber, all from the same [compiled] design, rack and
 * [profile].
 *
 * It is not a data class because a screen uses it only for the very [compiled] it shows. States
 * compared by their contents would let a design compiled again to the same result keep the state of
 * the earlier compile, which that screen would then never use.
 *
 * @property guide the same design, its build guide naming the piece each strip comes from; it is
 *   [compiled] itself when no piece gives any.
 * @property leftovers what each planned piece leaves and the labels to pencil on it.
 * @property shopping what to buy for the strips no piece gives.
 * @property alsoPlannedBy the names of the other saved designs that plan on a piece, by its id.
 */
class BoardLumberState(
  override val compiled: CompiledDesign,
  val guide: CompiledDesign,
  val profile: ShopProfile,
  override val pieces: List<StockPiece>,
  val plan: LumberPlan,
  val leftovers: Map<PlannedPiece, LabelledLeftovers>,
  val shopping: Shopping,
  val alsoPlannedBy: Map<String, List<String>> = emptyMap(),
) : LumberOfBoard {
  /** The same plan, beside other designs' plans. */
  internal fun withAlsoPlannedBy(others: Map<String, List<String>>) =
    BoardLumberState(compiled, guide, profile, pieces, plan, leftovers, shopping, others)
}

/**
 * A plan that is ready sooner than this, in milliseconds, comes without a word of planning it, and
 * until then the board's plan from before the change stays on screen.
 */
internal const val SAID_AFTER = 333L

/** How long the name of a piece being tried shows at least, in milliseconds, to be read. */
private const val EACH_NAMED_FOR = 400L

/**
 * The plan of one open board, worked out again whenever the design, the rack, the shop profile, the
 * woods or the units change. It is a view model so that turning a phone doesn't plan the board
 * afresh.
 *
 * @param compiled the open design's latest compile, null while it can't be built.
 * @param compute where planning runs, off the main thread.
 * @param scope where the plan is kept up to date; null means [viewModelScope].
 * @param alsoPlannedBy the other designs on each piece, which the library works out. A change in it
 *   plans nothing here again.
 * @param planner the app's planner, which remembers plans from one visit to the next.
 */
@OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
class BoardLumber(
  rack: SharedRack,
  compiled: Flow<CompiledDesign?>,
  profile: StateFlow<ShopProfile>,
  woods: StateFlow<Woods>,
  formatter: StateFlow<UnitFormatter>,
  compute: CoroutineDispatcher,
  scope: CoroutineScope? = null,
  alsoPlannedBy: Flow<Map<String, List<String>>> = flowOf(emptyMap()),
  private val planner: LumberPlanner = LumberPlanner(),
) : ViewModel() {
  /** What [state] had last, for [planning] to know whether it replaces a plan. */
  private val last = MutableStateFlow<LumberOfBoard?>(null)

  /** Null while the rack loads or is locked, and while the design can't be built. */
  val state: StateFlow<LumberOfBoard?> =
    combine(
        rack.load,
        // The editor's state changes with every key typed, and most changes bring no new compile.
        compiled.distinctUntilChanged { old, new -> old === new },
        profile,
        woods,
        formatter,
      ) { load, design, shop, known, f ->
        if (load is RackLoad.Ready && design != null) Board(design, load.rack, shop, known, f)
        else null
      }
      // A plan under way is of no use once something it is made from has changed.
      .flatMapLatest { board -> board?.let(::planning) ?: flowOf(null) }
      .onEach { last.value = it }
      .combine(alsoPlannedBy) { lumber, others ->
        if (lumber is BoardLumberState) lumber.withAlsoPlannedBy(others) else lumber
      }
      .flowOn(compute)
      .stateIn(scope ?: viewModelScope, SharingStarted.Eagerly, null)

  /**
   * That [board] is being planned, then its plan. What is being tried changes far faster than it
   * can be read, so it is looked at now and then. Each name is that of the piece tried just then.
   *
   * Most plans are ready at once, so one the same board has already stays until then: taking it
   * away for a moment would only make the screen jump. One of an earlier compile is not this
   * board's.
   */
  private fun planning(board: Board): Flow<LumberOfBoard> = channelFlow {
    // A change is only heard of while this doesn't hold the thread, so let the next one in first.
    yield()
    val pieces = board.rack.inRack()
    val trying = MutableStateFlow<StockPiece?>(null)
    val telling = launch {
      val unnamed = CheckingLumber(board.compiled, pieces, null)
      val before = last.value
      if (before !is BoardLumberState || before.compiled !== board.compiled) send(unnamed)
      delay(SAID_AFTER)
      if (trying.value == null) send(unnamed)
      while (true) {
        val piece = trying.filterNotNull().first()
        send(CheckingLumber(board.compiled, pieces, piece.label))
        delay(EACH_NAMED_FOR)
      }
    }
    val planned = planner.plan(board) { trying.value = it }
    // Joined, so that nothing is said of planning once the plan is there.
    telling.cancelAndJoin()
    send(planned)
  }
}

/** All that a board's plan is made from and written with. */
private class Board(
  val compiled: CompiledDesign,
  val rack: Rack,
  val profile: ShopProfile,
  val woods: Woods,
  val formatter: UnitFormatter,
)

/**
 * The packet's lumber for exactly the [compiled] design it is made from, which [BoardLumber] may
 * not have got to yet. It waits for the finished plan, the one the Lumber tab shows, and shares its
 * search. Null when [rack] gives nothing to plan from.
 */
internal suspend fun LumberPlanner.packetLumber(
  compiled: CompiledDesign,
  rack: RackLoad?,
  profile: ShopProfile,
  woods: Woods,
  formatter: UnitFormatter,
): PacketLumber? {
  val ready = rack as? RackLoad.Ready ?: return null
  val planned = plan(Board(compiled, ready.rack, profile, woods, formatter))
  // Only a board in progress holds its pieces, and none can be started yet.
  return PacketLumber(planned.plan, planned.leftovers, planned.shopping, held = false)
}

private suspend fun LumberPlanner.plan(
  board: Board,
  trying: (StockPiece) -> Unit = {},
): BoardLumberState {
  val pieces = board.rack.inRack()
  val (plan, shopping) = plan(stripsOf(board.compiled.cutList), pieces, board.profile, trying)
  return BoardLumberState(
    compiled = board.compiled,
    guide = board.compiled.withLumber(plan, board.woods, board.profile, board.formatter),
    profile = board.profile,
    pieces = pieces,
    plan = plan,
    leftovers = board.rack.leftoversOf(plan, board.profile),
    shopping = shopping,
  )
}
