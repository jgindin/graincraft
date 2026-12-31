package com.gindin.graincraft.app.ui.lumber

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Leftovers
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.Shopping
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.stock.leftovers
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.shoppingFor
import com.gindin.graincraft.core.stock.stripsOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/**
 * How a design's strips come from the owner's lumber, all from the same [compiled] design, rack and
 * [profile].
 *
 * It is not a data class because a screen uses it only for the very [compiled] it shows. States
 * compared by their contents would let a design compiled again to the same result keep the state of
 * the earlier compile, which that screen would then never use.
 *
 * @property pieces the pieces the plan could use: those in the rack.
 * @property leftovers what each planned piece leaves, by the piece's id.
 * @property shopping what to buy for the strips no piece gives.
 */
class BoardLumberState(
  val compiled: CompiledDesign,
  val profile: ShopProfile,
  val pieces: List<StockPiece>,
  val plan: LumberPlan,
  val leftovers: Map<String, Leftovers>,
  val shopping: Shopping,
)

/**
 * The plan of one open board, worked out again whenever the design, the rack or the shop profile
 * changes. It is a view model so that turning a phone doesn't plan the board afresh.
 *
 * @param compiled the open design's latest compile, null while it can't be built.
 * @param compute where planning runs, off the main thread.
 * @param scope where the plan is kept up to date; null means [viewModelScope].
 */
class BoardLumber(
  rack: SharedRack,
  compiled: Flow<CompiledDesign?>,
  profile: StateFlow<ShopProfile>,
  compute: CoroutineDispatcher,
  scope: CoroutineScope? = null,
) : ViewModel() {
  /** Null while the rack loads or is locked, and while the design can't be built. */
  val state: StateFlow<BoardLumberState?> =
    combine(
        rack.load,
        // The editor's state changes with every key typed, and most changes bring no new compile.
        compiled.distinctUntilChanged { old, new -> old === new },
        profile,
      ) { load, design, shop ->
        if (load is RackLoad.Ready && design != null) plan(design, load.rack.inRack(), shop)
        else null
      }
      .flowOn(compute)
      .stateIn(scope ?: viewModelScope, SharingStarted.Eagerly, null)
}

private fun plan(
  compiled: CompiledDesign,
  pieces: List<StockPiece>,
  profile: ShopProfile,
): BoardLumberState {
  val plan = planLumber(stripsOf(compiled.cutList), pieces, profile)
  return BoardLumberState(
    compiled = compiled,
    profile = profile,
    pieces = pieces,
    plan = plan,
    leftovers =
      plan.pieces.associate { it.piece.id to leftovers(it.piece.size, it.sections, profile) },
    shopping = shoppingFor(plan.unplaced, profile),
  )
}
