package com.jaygindin.graincraft.app.ui.rack

import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.data.RackStore
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.inch
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.RemovalReason
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** Loading, locking, changing and saving the rack. */
@OptIn(ExperimentalCoroutinesApi::class)
class RackViewModelTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private val profile = MutableStateFlow(ShopProfile())

  /** A store whose load waits for [loaded], so a test can act while the rack is loading. */
  private class SlowStore(val inner: FakeWorkspaceStore) : RackStore by inner {
    val loaded = CompletableDeferred<Unit>()

    override suspend fun loadRack(): RackLoad {
      loaded.await()
      return inner.loadRack()
    }
  }

  @Test
  fun settingsSaved() {
    val store = mockupStore()
    val vm = rackViewModel(store)
    vm.setSettings(vm.ready().settings.copy(roughEdgeAllowance = inch(0, 1, 2)))
    assertEquals(inch(0, 1, 2), store.savedRacks.last().settings.roughEdgeAllowance)
    assertEquals(inch(5, 3, 4), vm.ready().row("CHE 1").check.size.width)
  }

  @Test
  fun lockedStates() {
    assertIs<RackUiState.Newer>(
      rackViewModel(FakeWorkspaceStore(rack = RackLoad.Newer)).state.value,
    )

    val store = FakeWorkspaceStore(rack = RackLoad.Unreadable("rack.json"), clock = { 7L })
    val vm = rackViewModel(store)
    assertEquals(RackUiState.Unreadable("rack.json"), vm.state.value)
    vm.startNewRack()
    val ready = vm.ready()
    assertTrue(ready.rows.isEmpty())
    assertEquals("rack.unreadable-7.json", ready.keptFile)
    assertIs<RackLoad.Ready>(store.rack)
  }

  @Test
  fun nothingChangesBeforeTheRackLoads() {
    val store = SlowStore(mockupStore())
    val vm =
      RackViewModel(
        store,
        MutableStateFlow(Woods(emptyList())),
        profile,
        { 42L },
        { "new" },
        Dispatchers.Unconfined,
      )
    vm.update { Rack() }
    assertIs<RackUiState.Loading>(vm.state.value)
    store.loaded.complete(Unit)
    assertEquals(listOf("CHE 1", "WAL 4", "WAL 4.1"), vm.ready().labels())
    assertTrue(store.inner.savedRacks.isEmpty())
  }

  @Test
  fun aChangeIsShownAndSaved() {
    val store = mockupStore()
    val vm = rackViewModel(store)
    vm.update { it.remove("che-1", RemovalReason.USED, "", 42L) }
    assertEquals(listOf("WAL 4", "WAL 4.1"), vm.ready().labels())
    assertEquals(42L, store.savedRacks.last().pieces.single { it.id == "che-1" }.removed?.atMillis)
  }
}
