package com.jaygindin.graincraft.app.ui.rack

import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.inch
import com.jaygindin.graincraft.app.testutil.stockPiece
import com.jaygindin.graincraft.app.testutil.surfaced
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.Verdict
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** The rack's rows: order, verdicts, filters and marks. */
@OptIn(ExperimentalCoroutinesApi::class)
class RackRowsTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private val profile = MutableStateFlow(ShopProfile())

  @Test
  fun rowsSortedAndChecked() {
    val ready = rackViewModel(mockupStore(), profile).ready()
    assertEquals(listOf("CHE 1", "WAL 4", "WAL 4.1"), ready.labels())
    assertEquals("American Cherry", ready.row("CHE 1").woodName)
    assertEquals(Verdict.NOT_WORTH_KEEPING, ready.row("WAL 4.1").check.verdict)
    assertEquals(Verdict.WORTH_KEEPING, ready.row("WAL 4").check.verdict)
    assertEquals(1, ready.reviewCount)
    assertEquals(listOf("american-cherry", "black-walnut"), ready.woodsInRack.map { it.id })
  }

  @Test
  fun verdictsFollowShopProfile() {
    val vm = rackViewModel(mockupStore(), profile)
    profile.value = ShopProfile(minPanelLength = inch(10))
    vm.setSettings(vm.ready().settings.copy(shortestWorthKeeping = inch(8)))
    val ready = vm.ready()
    assertEquals(Verdict.WORTH_KEEPING, ready.row("WAL 4.1").check.verdict)
    assertEquals(0, ready.reviewCount)
  }

  @Test
  fun keptAnywayIsNotReviewed() {
    val vm = rackViewModel(mockupStore(), profile)
    vm.update { it.keepAnyway("wal-4-1", true) }
    assertEquals(0, vm.ready().reviewCount)
  }

  @Test
  fun searchAndFilter() {
    val vm = rackViewModel(mockupStore(), profile)
    vm.search("BIN 2")
    assertEquals(listOf("WAL 4", "WAL 4.1"), vm.ready().labels())
    vm.search("cherry")
    assertEquals(listOf("CHE 1"), vm.ready().labels())
    vm.search("wal 4.1")
    assertEquals(listOf("WAL 4.1"), vm.ready().labels())
    vm.search("")
    vm.filterWood("american-cherry")
    assertEquals(listOf("CHE 1"), vm.ready().labels())
    vm.filterWood(null)
    vm.showRemoved(true)
    assertEquals(listOf("CHE 1", "WAL 3", "WAL 4", "WAL 4.1"), vm.ready().labels())
    // Removed pieces are not in the totals, whether shown or not.
    assertEquals(3, vm.ready().totals.all.pieces)
  }

  @Test
  fun unknownWoodShowsCode() {
    val rack =
      Rack(
        pieces =
          listOf(stockPiece("o", "OLIV 1", "custom-olive", surfaced(inch(1), inch(3), inch(20)))),
        codes = mapOf("custom-olive" to "OLIV"),
      )
    val row = rackViewModel(FakeWorkspaceStore(rack = RackLoad.Ready(rack))).ready().rows.single()
    assertEquals("Unknown wood (OLIV)", row.woodName)
    assertNull(row.wood)
    assertEquals(Verdict.WORTH_KEEPING, row.check.verdict)
  }

  @Test
  fun duplicateAndMissingParentMarks() {
    val size = surfaced(inch(1), inch(3), inch(20))
    val rack =
      Rack(
        pieces =
          listOf(
            stockPiece("a", "WAL 3", "black-walnut", size),
            stockPiece("b", "WAL 3", "black-walnut", size),
            stockPiece("c", "WAL 5.1", "black-walnut", size, parentId = "gone"),
          ),
      )
    val ready = rackViewModel(FakeWorkspaceStore(rack = RackLoad.Ready(rack))).ready()
    assertEquals(listOf(true, true, false), ready.rows.map { it.duplicateLabel })
    assertEquals(listOf(false, false, true), ready.rows.map { it.missingParent })
  }
}
