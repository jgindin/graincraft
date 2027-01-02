package com.gindin.graincraft.app.ui.lumber

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.guide.withLumber
import com.gindin.graincraft.core.packet.PacketLumber
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.CutListPlan
import com.gindin.graincraft.core.stock.LabelledLeftovers
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.Shopping
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.stock.leftoversOf
import com.gindin.graincraft.core.stock.planCutList
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.yield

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
 * @property pieces the pieces the plan could use: those in the rack.
 * @property leftovers what each planned piece leaves and the labels to pencil on it, by the piece's
 *   id.
 * @property shopping what to buy for the strips no piece gives.
 * @property alsoPlannedBy the names of the other saved designs that plan on a piece, by its id.
 */
class BoardLumberState(
  val compiled: CompiledDesign,
  val guide: CompiledDesign,
  val profile: ShopProfile,
  val pieces: List<StockPiece>,
  val plan: LumberPlan,
  val leftovers: Map<String, LabelledLeftovers>,
  val shopping: Shopping,
  val alsoPlannedBy: Map<String, List<String>> = emptyMap(),
) {
  /** The same plan, beside other designs' plans. */
  internal fun withAlsoPlannedBy(others: Map<String, List<String>>) =
    BoardLumberState(compiled, guide, profile, pieces, plan, leftovers, shopping, others)
}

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
 */
@OptIn(ExperimentalCoroutinesApi::class) // mapLatest
class BoardLumber(
  rack: SharedRack,
  compiled: Flow<CompiledDesign?>,
  profile: StateFlow<ShopProfile>,
  woods: StateFlow<Woods>,
  formatter: StateFlow<UnitFormatter>,
  compute: CoroutineDispatcher,
  scope: CoroutineScope? = null,
  alsoPlannedBy: Flow<Map<String, List<String>>> = flowOf(emptyMap()),
) : ViewModel() {
  /** Null while the rack loads or is locked, and while the design can't be built. */
  val state: StateFlow<BoardLumberState?> =
    combine(
        rack.load,
        // The editor's state changes with every key typed, and most changes bring no new compile.
        compiled.distinctUntilChanged { old, new -> old === new },
        profile,
        woods,
        formatter,
      ) { load, design, shop, known, f ->
        if (load is RackLoad.Ready && design != null)
          suspend { planBoard(design, load.rack, shop, known, f) }
        else null
      }
      // A plan under way is of no use once something it is made from has changed. That is only
      // heard of while planning runs by itself, which it does after a yield.
      .mapLatest { plan ->
        yield()
        plan?.invoke()
      }
      .combine(alsoPlannedBy) { planned, others -> planned?.withAlsoPlannedBy(others) }
      .flowOn(compute)
      .stateIn(scope ?: viewModelScope, SharingStarted.Eagerly, null)
}

/**
 * The packet's lumber for exactly the [compiled] design it is made from, planned afresh:
 * [BoardLumber] may still be at an earlier compile or rack. Null when [rack] gives nothing to plan
 * from.
 */
internal suspend fun packetLumber(
  compiled: CompiledDesign,
  rack: RackLoad?,
  profile: ShopProfile,
  woods: Woods,
  formatter: UnitFormatter,
): PacketLumber? {
  val ready = rack as? RackLoad.Ready ?: return null
  val planned = planBoard(compiled, ready.rack, profile, woods, formatter)
  // Only a board in progress holds its pieces, and none can be started yet.
  return PacketLumber(planned.plan, planned.leftovers, planned.shopping, held = false)
}

/**
 * [planCutList] for as long as the caller isn't cancelled: a board of many different strips takes a
 * while to plan from a large rack.
 */
internal suspend fun planWhileWanted(
  parts: List<CutPart>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
): CutListPlan {
  val context = currentCoroutineContext()
  return planCutList(parts, pieces, profile) { context.ensureActive() }
}

private suspend fun planBoard(
  compiled: CompiledDesign,
  rack: Rack,
  profile: ShopProfile,
  woods: Woods,
  formatter: UnitFormatter,
): BoardLumberState {
  val pieces = rack.inRack()
  val (plan, shopping) = planWhileWanted(compiled.cutList, pieces, profile)
  return BoardLumberState(
    compiled = compiled,
    guide = compiled.withLumber(plan, woods, profile, formatter),
    profile = profile,
    pieces = pieces,
    plan = plan,
    leftovers = rack.leftoversOf(plan, profile),
    shopping = shopping,
  )
}
