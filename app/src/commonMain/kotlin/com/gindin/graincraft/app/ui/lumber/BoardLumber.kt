package com.gindin.graincraft.app.ui.lumber

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.BoardBuild
import com.gindin.graincraft.core.stock.LabelledLeftovers
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.Shopping
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.claim
import com.gindin.graincraft.core.stock.markBuilt
import com.gindin.graincraft.core.stock.recordCuts
import com.gindin.graincraft.core.stock.release
import com.gindin.graincraft.core.stock.stop
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * What is known of how a board comes from the owner's lumber: that it is being planned, or the
 * finished plan. Nothing of a plan shows before it is finished, so nobody cuts from one that is
 * about to change.
 */
sealed interface LumberOfBoard {
  /** The very design this is for. */
  val compiled: CompiledDesign

  /** The pieces a plan can use: those in the rack that no board holds. */
  val pieces: List<StockPiece>

  /** The design's board in progress. */
  val build: BoardBuild?

  /** [compiled] with its build guide naming the owner's pieces, as far as they are settled. */
  val guide: CompiledDesign

  /** Where the cut list says strips are from, or null when none is from the owner's pieces. */
  val sources: LumberPlan?

  /** Whether the owner's lumber has anything to do with the board. */
  val hasLumber: Boolean
    get() = pieces.isNotEmpty() || build != null
}

/**
 * The board is being planned.
 *
 * @property trying the label of the piece being tried, or null while the plan hasn't taken long
 *   enough to say so.
 * @property sources the cuts of the board in progress that still serve, as they need no plan.
 */
class CheckingLumber(
  override val compiled: CompiledDesign,
  override val pieces: List<StockPiece>,
  val trying: PieceLabel?,
  override val build: BoardBuild? = null,
  override val guide: CompiledDesign = compiled,
  override val sources: LumberPlan? = null,
) : LumberOfBoard

/**
 * That more lumber is being looked for.
 *
 * @property trying as in [CheckingLumber].
 */
class Looking(val trying: PieceLabel?)

/**
 * What to show beside [compiled]. An edit shows a moment before its planning starts, and is then
 * being planned as well. It is null when there is no lumber to plan from.
 */
internal fun LumberOfBoard?.beside(compiled: CompiledDesign): LumberOfBoard? =
  when {
    this == null || !hasLumber -> null
    this.compiled === compiled -> this
    else -> CheckingLumber(compiled, pieces, null, build)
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
 * @property build the board in progress, whose [plan] is then the one it is held to, with the cuts
 *   that are made.
 * @property stale whether that plan is for an earlier version of the board. The [guide] and the
 *   [sources] then have only its cuts that still serve.
 * @property looking that what else the rack can give [build] isn't known yet. An [offer] is then
 *   the one from before, and that there is none says nothing.
 * @property inUse the pieces the plan would use if another board didn't hold them, with its name.
 * @property offer what pieces that no board holds can give of the strips [build] is missing.
 * @property lost what [build] held until something happened to it.
 */
class BoardLumberState(
  override val compiled: CompiledDesign,
  override val guide: CompiledDesign,
  val profile: ShopProfile,
  override val pieces: List<StockPiece>,
  val plan: LumberPlan,
  val leftovers: Map<PlannedPiece, LabelledLeftovers>,
  val shopping: Shopping,
  val alsoPlannedBy: Map<String, List<String>> = emptyMap(),
  override val build: BoardBuild? = null,
  val stale: Boolean = false,
  val inUse: List<Pair<StockPiece, String>> = emptyList(),
  val offer: LumberPlan? = null,
  val lost: List<LostClaim> = emptyList(),
  override val sources: LumberPlan? = plan,
  val looking: Looking? = null,
) : LumberOfBoard {
  override val hasLumber: Boolean
    get() = super.hasLumber || inUse.isNotEmpty()

  /** The same plan, with what is known of other boards. */
  internal fun with(
    alsoPlannedBy: Map<String, List<String>> = this.alsoPlannedBy,
    inUse: List<Pair<StockPiece, String>> = this.inUse,
    offer: LumberPlan? = this.offer,
    looking: Looking? = this.looking,
  ) =
    BoardLumberState(
      compiled,
      guide,
      profile,
      pieces,
      plan,
      leftovers,
      shopping,
      alsoPlannedBy,
      build,
      stale,
      inUse,
      offer,
      lost,
      sources,
      looking,
    )
}

/**
 * The plan of one open board, worked out again whenever the design, the rack, the shop profile, the
 * woods or the units change, and what the owner does with it: starting the board, recording its
 * cuts, planning it again, stopping it and marking it as built. Those change only the rack. It is a
 * view model so that turning a phone doesn't plan the board afresh.
 *
 * @param compiled the open design's latest compile, null while it can't be built.
 * @param compute where planning runs, off the main thread.
 * @param scope where the plan is kept up to date; null means [viewModelScope].
 * @param alsoPlannedBy the other designs on each piece, which the library works out. A change in it
 *   plans nothing here again.
 * @param names the saved designs' names by id, which say what boards hold other pieces.
 * @param planner the app's planner, which remembers plans from one visit to the next.
 */
@OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
class BoardLumber(
  private val rack: SharedRack,
  compiled: Flow<CompiledDesign?>,
  profile: StateFlow<ShopProfile>,
  woods: StateFlow<Woods>,
  formatter: StateFlow<UnitFormatter>,
  compute: CoroutineDispatcher,
  scope: CoroutineScope? = null,
  alsoPlannedBy: Flow<Map<String, List<String>>> = flowOf(emptyMap()),
  names: Flow<Map<String, String>> = flowOf(emptyMap()),
  private val planner: LumberPlanner = LumberPlanner(),
) : ViewModel() {
  /** What [state] had last, for [planning] to know whether it replaces a plan. */
  private val last = MutableStateFlow<LumberOfBoard?>(null)

  /** The id of the board in progress that the owner asked to plan again, until that is done. */
  private val replanning = MutableStateFlow<String?>(null)

  /** Null while the rack loads or is locked, and while the design can't be built. */
  private val boards: Flow<Board?> =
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
      .combine(combine(names.distinctUntilChanged(), replanning, ::Pair)) { board, (named, again) ->
        board?.among(named, again)
      }

  /** Null when there is no board to plan. */
  val state: StateFlow<LumberOfBoard?> =
    boards
      // A plan under way is of no use once something it is made from has changed.
      .flatMapLatest { board -> board?.let(::planning) ?: flowOf(null) }
      .onEach { last.value = it }
      .combine(alsoPlannedBy) { lumber, others ->
        if (lumber is BoardLumberState) lumber.with(alsoPlannedBy = others) else lumber
      }
      .flowOn(compute)
      .stateIn(scope ?: viewModelScope, SharingStarted.Eagerly, null)

  /** The dialog that starts the board. */
  internal val starting = StartBoard(rack, boards, planner, compute, scope ?: viewModelScope)

  /** The dialogs that record the board's cuts and mark it as built. */
  internal val finishing = FinishBoard(rack, profile)

  /**
   * That [board] is being planned, then its plan. Most plans are ready at once, so one the same
   * board has already stays until then: taking it away for a moment would only make the screen
   * jump. One of an earlier compile is not this board's. A board in progress has its plan, and only
   * what more the rack could give it has to be searched for.
   */
  private fun planning(board: Board): Flow<LumberOfBoard> = channelFlow {
    // A change is only heard of while this doesn't hold the thread, so let the next one in first.
    yield()
    val build = board.build
    if (build != null && board.replanned != build.id) {
      lookForMore(board, board.held(build))
      return@channelFlow
    }
    val before = last.value
    val say: suspend (PieceLabel?) -> Unit = {
      send(board.checking(it))
    }
    if (before !is BoardLumberState || before.compiled !== board.compiled) say(null)
    if (build == null) {
      send(sayingWhatIsTried(say) { planner.plan(board, it) })
    } else {
      val plan = sayingWhatIsTried(say) { planner.planAgain(board, build, it) }
      // The rack and the request then change together, and the plan they leave is sent after.
      withContext(Dispatchers.Main) { claimAgain(board, build, plan) }
    }
  }

  /**
   * What the board holds, then what the rack could give of the strips it misses. Until that is
   * known nothing is said of what there is to buy. An offer for the same strips stays for the
   * moment that most searches take.
   */
  private suspend fun ProducerScope<LumberOfBoard>.lookForMore(
    board: Board,
    held: BoardLumberState,
  ) {
    if (held.stale || held.plan.unplaced.isEmpty()) {
      send(held)
      return
    }
    val before = (last.value as? BoardLumberState)?.takeIf { it.misses(held) }
    send(
      held.with(
        inUse = before?.inUse.orEmpty(),
        offer = before?.offer,
        looking = Looking(null),
      ),
    )
    send(
      sayingWhatIsTried({ send(held.with(looking = Looking(it))) }) {
        planner.withOffer(board, held, it)
      },
    )
  }

  /**
   * Starts the board with exactly the plan that the dialog shows, which leaves out the pieces
   * [without].
   *
   * @return false when that plan isn't there, or the rack has changed so that it can't be used.
   *   Nothing is claimed then.
   */
  fun start(without: Set<String>): Boolean = starting.start(without)

  /** The board in progress takes the pieces it is offered. */
  fun claimOffer() {
    val shown = state.value as? BoardLumberState
    val build = shown?.build
    val offer = shown?.offer
    // When the rack has changed since, this does nothing and the offer is being made again.
    if (build != null && offer != null) {
      rack.update { it.claim(build.id, offer, rack.now()) }
    }
  }

  /**
   * Plans the board in progress again for the design as it is now: what is cut already and still
   * serves is kept, the other pieces are released, and the rest is planned from all that is free.
   * Until that plan is there the board keeps its pieces.
   */
  fun planAgain() {
    replanning.value = state.value?.build?.id
  }

  /**
   * Gives [build] the [plan] made for [board]. If the rack has changed meanwhile so that it can't
   * be used, the board is being planned once more by then, and the request stands.
   */
  private fun claimAgain(board: Board, build: BoardBuild, plan: LumberPlan) {
    if (replanning.value != build.id) return
    val claimed = rack.update { it.claimAgain(board, build, plan, rack.now()) }
    val unchanged = (rack.load.value as? RackLoad.Ready)?.rack == board.rack
    if (claimed || unchanged) replanning.value = null
  }

  /** Makes the board in progress a design again. */
  fun stop() {
    val build = state.value?.build ?: return
    rack.update { it.stop(build.id) }
  }

  /**
   * Records what came out of a piece the board holds: [marked] is the size of the end that keeps
   * its label, null when it is used up, and the [leftovers] get the labels after it in their order.
   * The [spoiled] strips are needed again.
   *
   * @return false when the board doesn't hold the piece as the open dialog shows it, or the sizes
   *   can't be. Nothing is recorded then.
   */
  fun record(
    pieceId: String,
    marked: PieceSize?,
    leftovers: List<PieceSize>,
    spoiled: Set<Int>,
  ): Boolean {
    val shown = finishing.recording.value
    val buildId = shown?.buildId ?: state.value?.build?.id ?: return false
    val cuts = RecordedCuts(marked, leftovers, spoiled)
    val recorded = rack.update {
      require(shown == null || shown.standsIn(it)) { "the piece or its claim has changed" }
      it.recordCuts(buildId, pieceId, cuts, rack::newId, rack.now())
    }
    if (recorded) finishing.closeRecord()
    return recorded
  }

  /** Gives up a piece the board holds, whose strips are then needed from elsewhere. */
  fun release(pieceId: String) {
    val buildId = finishing.marking.value ?: state.value?.build?.id ?: return
    rack.update { it.release(buildId, pieceId, LostReason.RELEASED) }
  }

  /**
   * Marks the board in progress as built.
   *
   * @return false while it still holds a piece, which stays so.
   */
  fun markBuilt(): Boolean {
    val buildId = finishing.marking.value ?: state.value?.build?.id ?: return false
    val built = rack.update { it.markBuilt(buildId, rack.now()) }
    if (built) finishing.closeMarkBuilt()
    return built
  }
}
