package com.gindin.graincraft.app.ui.library

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.ui.editor.nameOf
import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import com.gindin.graincraft.core.fabrication.formatBoardFeet
import com.gindin.graincraft.core.guide.joinAnd
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.BoardBuild
import com.gindin.graincraft.core.stock.CutListPlan
import com.gindin.graincraft.core.stock.Shopping
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.buildOf
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.stock.stripsOf
import com.gindin.graincraft.core.stock.unclaimed
import com.gindin.graincraft.core.wood.Woods
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MOST_WOODS_NAMED = 2

/**
 * What the pieces that no board holds give one design, as if it were the only one.
 *
 * @property pieceIds the pieces its plan cuts.
 * @property shopping what to buy for the strips no piece gives.
 */
data class DesignLumber(val pieceIds: Set<String>, val shopping: Shopping) {
  val canBuild: Boolean
    get() = shopping.nothingToBuy
}

private fun CutListPlan.designLumber() =
  DesignLumber(plan.pieces.map { it.piece.id }.toSet(), shopping)

/**
 * What a design that can't be built yet is short of, in the board feet its Lumber tab gives. An
 * amount that would round to nothing is "some", because something is still missing.
 */
fun shortText(shopping: Shopping, woods: Woods): String {
  val byWood =
    shopping.lines
      .groupBy { it.lumber.speciesId }
      .mapValues { (_, lines) -> lines.sumOf { it.lumber.boardFeet } }
  if (byWood.size > MOST_WOODS_NAMED) {
    val amount = boardFeetOrNull(shopping.total)?.let { "$it in" } ?: "some of"
    return "Short $amount ${byWood.size} woods"
  }
  return "Short " +
    joinAnd(byWood.map { (id, bf) -> "${boardFeetOrNull(bf) ?: "some"} ${woods.nameOf(id)}" })
}

private fun boardFeetOrNull(bf: Double): String? =
  formatBoardFeet(bf).takeIf { it != formatBoardFeet(0.0) }

/**
 * Plans every listed design from the rack, off the main thread, and keeps the plans to the designs,
 * the rack and the shop profile of the moment: one made from anything earlier goes at once, before
 * its replacement is worked out. It reuses the compiled designs, so a change to the rack compiles
 * nothing. Call it on the main thread.
 *
 * Every design gets the quick search first, so that a large library isn't slow. Where that leaves a
 * design short of lumber it may yet find, the design has no plan until the longer search is done,
 * one design at a time. So a card never says "Short" of a board whose Lumber tab has everything.
 *
 * @param profile the shop profile now. Designs compiled with another wait to be compiled again.
 * @param compute where planning runs.
 * @param planner the app's planner, which the Lumber tab uses too.
 */
class LibraryPlanner(
  rack: StateFlow<RackLoad?>,
  private val profile: () -> ShopProfile,
  private val scope: CoroutineScope,
  private val compute: CoroutineDispatcher,
  private val planner: LumberPlanner,
) {
  /**
   * What the plans are made from: the strips by design id, the pieces that no board holds, or null
   * with no lumber at all, and the rest.
   */
  private data class Inputs(
    val strips: Map<String, List<StripNeed>>,
    val pieces: List<StockPiece>?,
    val profile: ShopProfile,
  )

  private val mutableLumber = MutableStateFlow(emptyMap<String, DesignLumber>())
  private val mutableBuilds = MutableStateFlow(emptyMap<String, BoardBuild>())
  private val mutableHasLumber = MutableStateFlow(false)
  private val mutableCanBuildOnly = MutableStateFlow(false)
  private var listed = Inputs(emptyMap(), null, profile())
  private var current = listed
  private var planning: Job? = null

  /**
   * By design id. A design that can't be compiled has none, nor has one still being planned, nor
   * any while the rack is locked or has no pieces. A design with a board in progress has none
   * either: what it takes is settled, and no longer in the way of the others. One that is built can
   * be built again, so it is planned as any other.
   */
  val lumber: StateFlow<Map<String, DesignLumber>> = mutableLumber.asStateFlow()

  /** The board in progress, or else built last, of each design that has one, by its id. */
  val builds: StateFlow<Map<String, BoardBuild>> = mutableBuilds.asStateFlow()

  /** Whether the rack has any pieces, for a board that is started too. */
  val hasLumber: StateFlow<Boolean> = mutableHasLumber.asStateFlow()

  /** Whether the owner asked for only the designs that can be built; kept while the app runs. */
  val canBuildOnly: StateFlow<Boolean> = mutableCanBuildOnly.asStateFlow()

  init {
    scope.launch {
      rack.collect { load ->
        val known = (load as? RackLoad.Ready)?.rack
        val pieces = known?.takeIf { it.inRack().isNotEmpty() }?.unclaimed()
        val started = known?.builds.orEmpty().map { it.designId }.toSet()
        mutableBuilds.value = started.associateWith { checkNotNull(known?.buildOf(it)) }
        listed = Inputs(listed.strips, pieces, listed.profile)
        mutableHasLumber.value = pieces != null
        update()
      }
    }
  }

  fun showCanBuildOnly(on: Boolean) {
    mutableCanBuildOnly.value = on
  }

  /** Plans [items], which were compiled with [compiledWith]. */
  fun list(items: List<LibraryItem>, compiledWith: ShopProfile) {
    val strips = items.mapNotNull { item ->
      item.compiled?.let { item.id to stripsOf(it.cutList) }
    }
    listed = Inputs(strips.toMap(), listed.pieces, compiledWith)
    update()
  }

  /** The shop profile may have changed. */
  fun inputsChanged() = update()

  private fun update() {
    val before = current
    val now =
      if (listed.profile == profile())
        listed.copy(strips = listed.strips.filterKeys { builds.value[it]?.inProgress != true })
      else Inputs(emptyMap(), listed.pieces, listed.profile)
    // The designs are often listed again as they were, which is no reason to begin anew.
    if (now == before && planning?.isActive == true) return
    planning?.cancel()
    current = now
    val kept =
      if (before.pieces == now.pieces && before.profile == now.profile)
        lumber.value.filterKeys { now.strips[it] == before.strips[it] }
      else emptyMap()
    mutableLumber.value = kept
    val missing = now.strips - kept.keys
    val pieces = now.pieces
    if (pieces == null || missing.isEmpty()) return
    planning = scope.launch {
      val quick =
        withContext(compute) {
          missing.mapValues { (_, strips) ->
            // A large library takes a while, and a newer rack may have made this one pointless.
            ensureActive()
            planner.quickPlan(strips, pieces, now.profile)
          }
        }
      val (settled, open) = quick.entries.partition { it.value.isSettled }
      mutableLumber.value = kept + settled.associate { (id, plan) -> id to plan.designLumber() }
      for ((id) in open) {
        val plan =
          withContext(compute) {
            planner.plan(missing.getValue(id), pieces, now.profile)
          }
        mutableLumber.value += id to plan.designLumber()
      }
    }
  }
}

/**
 * For the open design [id]: the names of the other saved designs whose plans cut each piece, by the
 * piece's id, in the library's order.
 */
internal fun LibraryViewModel.alsoPlannedBy(id: String): Flow<Map<String, List<String>>> =
  combine(state, lumber) { library, lumber ->
      library.items
        .filter { it.id != id }
        .flatMap { item -> lumber[item.id]?.pieceIds.orEmpty().map { it to item.name } }
        .groupBy({ (piece, _) -> piece }, { (_, name) -> name })
    }
    .distinctUntilChanged()
