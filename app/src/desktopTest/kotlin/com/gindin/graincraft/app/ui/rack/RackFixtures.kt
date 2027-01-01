package com.gindin.graincraft.app.ui.rack

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.RackStore
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.mockupRack
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

/** The app's rack over [store], with a fixed time, and an id for new pieces that is as well. */
internal fun sharedRack(store: RackStore, newId: () -> String = { "new" }) =
  SharedRack(store, clock = { 42L }, newId)

/** A rack view model over [store], checking on the calling thread. */
internal fun rackViewModel(
  store: RackStore,
  profile: MutableStateFlow<ShopProfile> = MutableStateFlow(ShopProfile()),
) = rackViewModel(sharedRack(store), profile)

/** A rack view model over a [rack] that other screens may share. */
internal fun rackViewModel(
  rack: SharedRack,
  profile: MutableStateFlow<ShopProfile> = MutableStateFlow(ShopProfile()),
  compute: CoroutineDispatcher = Dispatchers.Unconfined,
) =
  RackViewModel(
    rack,
    MutableStateFlow(Woods(emptyList())),
    profile,
    compute = compute,
  )

internal fun mockupStore() = FakeWorkspaceStore(rack = RackLoad.Ready(mockupRack()))

internal fun RackViewModel.ready() = assertIs<RackUiState.Ready>(state.value)

internal fun RackUiState.Ready.labels() = rows.map { it.piece.label.toString() }

internal fun RackUiState.Ready.row(label: String) = rows.single {
  it.piece.label.toString() == label
}
