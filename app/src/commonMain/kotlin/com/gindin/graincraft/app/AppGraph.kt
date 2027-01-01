package com.gindin.graincraft.app

import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.app.platform.Clock
import com.gindin.graincraft.app.platform.ExternalBrowser
import com.gindin.graincraft.app.platform.FileDialogs
import com.gindin.graincraft.app.sync.Storage
import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import com.gindin.graincraft.app.ui.preview.ArgbImageFactory
import com.gindin.graincraft.app.ui.rack.RackViewModel
import com.gindin.graincraft.app.ui.shop.ShopViewModel
import com.gindin.graincraft.app.ui.woods.WoodsViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow

/**
 * The platform services every screen may need, built once by the entry point and passed down; tests
 * build one from fakes.
 *
 * @param newId a fresh design id, safe to use as a file name.
 * @param images turns grain texture pixels into bitmaps for the board preview.
 * @param storage where the data is kept besides this device.
 * @param compute where the library compiles its designs and build diagrams place their labels, off
 *   the main thread; tests pass an immediate dispatcher so both are ready when the UI is idle.
 * @param lumberPlanner plans boards from the rack; the one for all screens, so that they agree.
 */
class AppGraph(
  val store: WorkspaceStore,
  val dialogs: FileDialogs,
  val browser: ExternalBrowser,
  val clock: Clock,
  val newId: () -> String,
  val images: ArgbImageFactory,
  val storage: Storage,
  val compute: CoroutineDispatcher = Dispatchers.Default,
  val lumberPlanner: LumberPlanner = LumberPlanner(),
)

/** What the Lumber screen, and a piece's details over a design, show of the shared [rack]. */
internal fun AppGraph.newRack(
  rack: SharedRack,
  woods: WoodsViewModel,
  shop: ShopViewModel,
  designs: Flow<Map<String, String>>,
) = RackViewModel(rack, woods.woods, shop.profile, designs, compute)
