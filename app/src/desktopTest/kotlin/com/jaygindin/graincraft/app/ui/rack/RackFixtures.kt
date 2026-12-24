package com.jaygindin.graincraft.app.ui.rack

import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.data.RackStore
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.mockupRack
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

/** A rack view model over [store], checking on the calling thread. */
internal fun rackViewModel(
  store: RackStore,
  profile: MutableStateFlow<ShopProfile> = MutableStateFlow(ShopProfile()),
) =
  RackViewModel(
    store,
    MutableStateFlow(Woods(emptyList())),
    profile,
    clock = { 42L },
    newId = { "new" },
    compute = Dispatchers.Unconfined,
  )

internal fun mockupStore() = FakeWorkspaceStore(rack = RackLoad.Ready(mockupRack()))

internal fun RackViewModel.ready() = assertIs<RackUiState.Ready>(state.value)

internal fun RackUiState.Ready.labels() = rows.map { it.piece.label.toString() }

internal fun RackUiState.Ready.row(label: String) = rows.single {
  it.piece.label.toString() == label
}
