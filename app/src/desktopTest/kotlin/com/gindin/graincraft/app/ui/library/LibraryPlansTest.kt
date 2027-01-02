package com.gindin.graincraft.app.ui.library

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.started
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The library's designs planned from the app's rack. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryPlansTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private fun platform(names: List<String>) =
    FakePlatform(storeWith(PlanLumber.w)).apply {
      names.forEachIndexed { i, name ->
        val id = name.lowercase()
        store.designs[id] = PreviewExamples.a.copy(id = id, name = name, updatedAtMillis = 100L - i)
      }
    }

  @Test
  fun aRackChangePlansAgainWithoutCompiling() = runTest {
    val platform = platform(listOf("First"))
    val rack = sharedRack(platform.store)
    val vm = libraryViewModel(platform, rack)
    val compiled = vm.state.value.items.single().compiled
    val listings = platform.store.listCount
    assertEquals(setOf("wal9", "wal14"), vm.lumber.value.getValue("first").pieceIds)

    rack.update { it.remove("wal9", RemovalReason.USED, "", 42L) }
    advanceUntilIdle()

    assertEquals(setOf("wal14"), vm.lumber.value.getValue("first").pieceIds)
    assertSame(compiled, vm.state.value.items.single().compiled)
    assertEquals(listings, platform.store.listCount)
  }

  @Test
  fun theCardsShowBeforeThePlansDo() = runTest {
    val compute = StandardTestDispatcher(testScheduler)
    val platform = FakePlatform(platform(listOf("First")).store, compute = compute)
    val vm =
      LibraryViewModel(
        platform.graph,
        sharedRack(platform.store),
        { Woods(emptyList()) },
        { ShopProfile() },
        compileDispatcher = Dispatchers.Unconfined,
      )
    assertEquals(1, vm.state.value.items.size)
    assertTrue(vm.lumber.value.isEmpty())

    runCurrent()

    assertEquals(setOf("first"), vm.lumber.value.keys)
  }

  @Test
  fun aChangedDesignNeverShowsBesideItsOldPlan() = runTest {
    // Queued, so that the unconfined collector below sees each change the moment it is made.
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val compute = StandardTestDispatcher(testScheduler)
    val platform = FakePlatform(platform(listOf("First")).store, compute = compute)
    val vm =
      LibraryViewModel(
        platform.graph,
        sharedRack(platform.store),
        { Woods(emptyList()) },
        { ShopProfile() },
        compileDispatcher = Dispatchers.Unconfined,
      )
    runCurrent()
    val old = vm.state.value.items.single().compiled
    val seen = mutableListOf<Set<String>>()
    backgroundScope.launch(Dispatchers.Unconfined) {
      vm.state.collect { if (it.items.single().compiled !== old) seen += vm.lumber.value.keys }
    }

    platform.store.designs["first"] = PreviewExamples.b.copy(id = "first", name = "First")
    vm.refresh()
    runCurrent()

    assertEquals(listOf(emptySet()), seen)
  }

  @Test
  fun aNewShopProfilePlansWithTheDesignsCompiledWithIt() = runTest {
    val platform = platform(listOf("First"))
    var profile = ShopProfile()
    val vm =
      LibraryViewModel(
        platform.graph,
        sharedRack(platform.store),
        { Woods(emptyList()) },
        { profile },
      )
    val before = vm.lumber.value.getValue("first").shopping.total

    profile = ShopProfile(kerf = inch(0, 1, 4))
    vm.inputsChanged()
    assertTrue(vm.lumber.value.isEmpty())
    advanceUntilIdle()

    assertTrue(vm.lumber.value.getValue("first").shopping.total > before)
  }

  /** Example Z: two copies of one board, neither started. */
  @Test
  fun twoDesignsOnOnePieceEachNameTheOther() = runTest {
    val vm = libraryViewModel(platform(listOf("First", "Second")))
    assertEquals(
      mapOf("wal9" to listOf("Second"), "wal14" to listOf("Second")),
      vm.alsoPlannedBy("first").first(),
    )
    assertEquals(
      mapOf("wal9" to listOf("First"), "wal14" to listOf("First")),
      vm.alsoPlannedBy("second").first(),
    )
  }

  @Test
  fun theOthersAreInTheLibrarysOrder() = runTest {
    val vm = libraryViewModel(platform(listOf("Zebra", "Open", "Ant")))
    assertEquals(listOf("Zebra", "Ant"), vm.alsoPlannedBy("open").first()["wal14"])

    vm.delete("zebra")
    assertEquals(listOf("Ant"), vm.alsoPlannedBy("open").first()["wal14"])
  }

  /** Another can be made of it, and then it wants the piece as any design does. */
  @Test
  fun aBuiltDesignIsNamedOnAPieceAndAStartedOneIsNot() = runTest {
    val platform = platform(listOf("First", "Second"))
    val started = Rack(PlanLumber.w).started(platform.store.designs.getValue("second"), "1")
    val others = mutableListOf<List<String>?>()
    for (builtAt in listOf(null, 9L)) {
      val builds = started.builds.map { it.copy(builtAtMillis = builtAt) }
      platform.store.rack = RackLoad.Ready(started.copy(builds = builds))
      others += libraryViewModel(platform).alsoPlannedBy("first").first()["wal14"]
    }
    assertEquals(listOf(null, listOf("Second")), others)
  }

  @Test
  fun aLockedRackNamesNoOthers() = runTest {
    val platform = platform(listOf("First", "Second"))
    platform.store.rack = RackLoad.Newer
    assertEquals(emptyMap(), libraryViewModel(platform).alsoPlannedBy("first").first())
  }
}
