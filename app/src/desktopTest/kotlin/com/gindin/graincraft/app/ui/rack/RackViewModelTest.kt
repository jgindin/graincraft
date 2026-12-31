package com.gindin.graincraft.app.ui.rack

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.RackStore
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.mockupRack
import com.gindin.graincraft.app.testutil.relabelledRack
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.wood.Woods
import java.io.IOException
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
  fun roughEdgeAllowanceFollowsShopProfile() {
    val profile = MutableStateFlow(ShopProfile())
    val vm = rackViewModel(mockupStore(), profile)
    profile.value = ShopProfile(roughEdgeAllowance = inch(0, 1, 2))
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

  @Test
  fun aSyncedRackIsShown() {
    val store = mockupStore()
    val vm = rackViewModel(store)
    store.changeOutside { rack = RackLoad.Ready(Rack()) }
    assertEquals(emptyList(), vm.ready().labels())
  }

  @Test
  fun aChangeThatASyncOvertookIsLeftOut() {
    val store = mockupStore()
    val vm = rackViewModel(store)
    vm.update { it.remove("che-1", RemovalReason.USED, "", 42L) }
    vm.update { it.remove("che-1", RemovalReason.DISCARDED, "", 43L) }
    assertEquals(1, store.savedRacks.size)
  }

  @Test
  fun aSaveSaysWhatItWasChangedFrom() {
    val inner = mockupStore()
    val bases = mutableListOf<Rack?>()
    val store =
      object : RackStore by inner {
        override suspend fun saveRack(rack: Rack, basedOn: Rack?): Rack {
          bases += basedOn
          return inner.saveRack(rack, basedOn)
        }
      }
    rackViewModel(store).update { it.keepAnyway("che-1", true) }
    assertEquals(listOf<Rack?>(mockupRack()), bases)
  }

  @Test
  fun boardsToRelabelAreCountedAndFoundByTheirPencilMark() {
    val vm = rackViewModel(FakeWorkspaceStore(rack = RackLoad.Ready(relabelledRack())))
    // WAL 3 is no longer in the rack, so nobody has to mark it.
    assertEquals(listOf(0, 2), vm.ready().groups.map { it.relabelCount })
    vm.search("WAL 2.1")
    assertEquals(listOf("WAL 4.1"), vm.ready().labels())
  }

  @Test
  fun aRackThatCannotBeSetAsideSaysSo() {
    val inner = FakeWorkspaceStore(rack = RackLoad.Unreadable("rack.json"))
    val store =
      object : RackStore by inner {
        override suspend fun startNewRack(): String = throw IOException("Permission denied")
      }
    val vm = rackViewModel(store)
    vm.startNewRack()
    assertIs<RackUiState.Unreadable>(vm.state.value)
    assertEquals(
      listOf("Couldn't start a new rack: Permission denied."),
      inner.notices.pending.value,
    )
  }
}
