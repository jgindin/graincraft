package com.gindin.graincraft.app.data

import com.gindin.graincraft.app.AppController
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.mockupRack
import com.gindin.graincraft.app.ui.rack.labels
import com.gindin.graincraft.app.ui.rack.mockupStore
import com.gindin.graincraft.app.ui.rack.rackViewModel
import com.gindin.graincraft.app.ui.rack.ready
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RemovalReason
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The one rack that every screen reads and changes. */
@OptIn(ExperimentalCoroutinesApi::class)
class SharedRackTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun bothScreensSeeOneRack() {
    val inner = mockupStore()
    val saving = CompletableDeferred<Unit>()
    val store =
      object : RackStore by inner {
        override suspend fun saveRack(rack: Rack, basedOn: Rack?): Rack {
          saving.await()
          return inner.saveRack(rack, basedOn)
        }
      }
    val rack = sharedRack(store)
    val first = rackViewModel(rack)
    val second = rackViewModel(rack)

    first.update { it.remove("che-1", RemovalReason.USED, "", 42L) }

    assertEquals(listOf("WAL 4", "WAL 4.1"), second.ready().labels())
    assertTrue(inner.savedRacks.isEmpty())
    saving.complete(Unit)
    assertEquals(1, inner.savedRacks.size)
  }

  @Test
  fun closingWaitsForTheLastChange() = runTest {
    val inner = mockupStore()
    val store =
      object : RackStore by inner {
        override suspend fun saveRack(rack: Rack, basedOn: Rack?): Rack {
          delay(100)
          return inner.saveRack(rack, basedOn)
        }
      }
    val rack = sharedRack(store)
    val controller = AppController()
    controller.finishBeforeClosing(rack::flush)
    // The second waits for the first, so it has not reached the disk yet.
    rack.update { it.keepAnyway("che-1", true) }
    rack.update { it.keepAnyway("che-1", false) }

    controller.prepareToClose(null)

    assertEquals(2, inner.savedRacks.size)
  }

  @Test
  fun aLockedRackIsNeverWritten() = runTest {
    for (locked in listOf(RackLoad.Newer, RackLoad.Unreadable("rack.json"))) {
      val store = FakeWorkspaceStore(rack = locked)
      val rack = sharedRack(store)

      assertFalse(rack.update { Rack() })
      rack.flush()

      assertTrue(store.savedRacks.isEmpty())
      assertEquals(locked, rack.load.value)
    }
  }

  @Test
  fun onlyAnUnreadableRackIsStartedAnew() = runTest {
    for (other in listOf(RackLoad.Newer, RackLoad.Ready(mockupRack()))) {
      val store = FakeWorkspaceStore(rack = other)

      assertNull(sharedRack(store).startNew())

      assertEquals(other, store.rack)
      assertEquals(emptyList(), store.notices.pending.value)
    }

    val store = FakeWorkspaceStore(rack = RackLoad.Unreadable("rack.json"), clock = { 7L })
    val rack = sharedRack(store)
    assertEquals("rack.unreadable-7.json", rack.startNew())
    assertEquals(RackLoad.Ready(Rack()), rack.load.value)
  }

  @Test
  fun aNewRackThatCannotBeStartedHasNoKeptName() = runTest {
    val inner = FakeWorkspaceStore(rack = RackLoad.Unreadable("rack.json"))
    val store =
      object : RackStore by inner {
        override suspend fun startNewRack(): String = throw IOException("Permission denied")
      }

    assertNull(sharedRack(store).startNew())

    assertEquals(
      listOf("Couldn't start a new rack: Permission denied."),
      inner.notices.pending.value,
    )
  }

  @Test
  fun leavingTheScreenDoesNotStopTheNewRack() = runTest {
    val inner = FakeWorkspaceStore(rack = RackLoad.Unreadable("rack.json"))
    val renaming = CompletableDeferred<Unit>()
    val store =
      object : RackStore by inner {
        override suspend fun startNewRack(): String {
          renaming.await()
          return inner.startNewRack()
        }
      }
    val rack = sharedRack(store)
    val screen = launch(UnconfinedTestDispatcher(testScheduler)) { rack.startNew() }

    screen.cancel()
    renaming.complete(Unit)

    assertEquals(RackLoad.Ready(Rack()), rack.load.value)
  }

  @Test
  fun aStaleChangeReturnsFalse() {
    val store = mockupStore()
    val rack = sharedRack(store)

    assertTrue(rack.update { it.remove("che-1", RemovalReason.USED, "", 42L) })
    assertFalse(rack.update { it.remove("che-1", RemovalReason.DISCARDED, "", 43L) })

    assertEquals(1, store.savedRacks.size)
  }

  @Test
  fun loadedWaitsForTheFirstRead() = runTest {
    val reading = CompletableDeferred<Unit>()
    val inner = mockupStore()
    val store =
      object : RackStore by inner {
        override suspend fun loadRack(): RackLoad {
          reading.await()
          return inner.loadRack()
        }
      }
    val rack = sharedRack(store)
    val loaded = async { rack.loaded() }
    runCurrent()
    assertFalse(loaded.isCompleted)

    reading.complete(Unit)

    assertEquals(inner.rack, loaded.await())
  }

  /** Whatever waits for the rack goes on without it. */
  @Test
  fun loadedIsNullWhenTheRackCouldNotBeRead() = runTest {
    val store =
      object : RackStore by mockupStore() {
        override suspend fun loadRack(): RackLoad = throw IOException("The disk is gone")
      }
    assertNull(sharedRack(store).loaded())
  }
}
