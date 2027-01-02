package com.gindin.graincraft.app.ui.rack

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.stockPiece
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.Removal
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.Verdict
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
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
    assertEquals("Black Cherry", ready.row("CHE 1").woodName)
    assertEquals(Verdict.NOT_WORTH_KEEPING, ready.row("WAL 4.1").check.verdict)
    assertEquals(Verdict.WORTH_KEEPING, ready.row("WAL 4").check.verdict)
    assertEquals(1, ready.reviewCount)
    assertEquals(listOf("american-cherry", "black-walnut"), ready.groups.map { it.woodId })
    val walnut = ready.groups[1]
    assertEquals("Black Walnut", walnut.woodName)
    assertEquals(listOf("WAL 4", "WAL 4.1"), walnut.rows.map { it.piece.label.toString() })
    assertEquals(2, walnut.total.pieces)
    assertEquals(1, walnut.reviewCount)
    assertEquals(0, ready.groups[0].reviewCount)
    assertFalse(ready.searching)
  }

  @Test
  fun verdictsFollowShopProfile() {
    val vm = rackViewModel(mockupStore(), profile)
    profile.value = ShopProfile(minPanelLength = inch(10), shortestWorthKeeping = inch(8))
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
  fun aNarrowPieceIsReviewedUntilItIsKeptAnyway() {
    val sliver =
      stockPiece("s", "WAL 9", "black-walnut", surfaced(inch(1), inch(0, 5, 8), inch(30)))
    val vm = rackViewModel(FakeWorkspaceStore(rack = RackLoad.Ready(Rack(listOf(sliver)))))
    assertEquals(Verdict.NOT_WORTH_KEEPING, vm.ready().row("WAL 9").check.verdict)
    assertEquals(1, vm.ready().reviewCount)
    vm.update { it.keepAnyway("s", true) }
    assertEquals(0, vm.ready().reviewCount)
  }

  @Test
  fun searchAndFilter() {
    val vm = rackViewModel(mockupStore(), profile)
    vm.search("BIN 2")
    assertEquals(listOf("WAL 4", "WAL 4.1"), vm.ready().labels())
    // Searching leaves only the woods with matching pieces, and opens them.
    assertEquals(listOf("black-walnut"), vm.ready().groups.map { it.woodId })
    assertTrue(vm.ready().searching)
    vm.search("cherry")
    assertEquals(listOf("CHE 1"), vm.ready().labels())
    vm.search("wal 4.1")
    assertEquals(listOf("WAL 4.1"), vm.ready().labels())
    vm.search("")
    vm.showRemoved(true)
    assertEquals(listOf("CHE 1", "WAL 3", "WAL 4", "WAL 4.1"), vm.ready().labels())
    // Removed pieces are not in the totals, whether shown or not.
    assertEquals(3, vm.ready().totals.all.pieces)
    assertEquals(2, vm.ready().groups[1].total.pieces)
  }

  @Test
  fun woodWithOnlyRemovedPiecesShowsOnlyWithRemoved() {
    val size = surfaced(inch(1), inch(3), inch(20))
    val gone = Removal(1L, RemovalReason.USED)
    val rack = Rack(listOf(stockPiece("m", "MAP 1", "hard-maple", size, removed = gone)))
    val vm = rackViewModel(FakeWorkspaceStore(rack = RackLoad.Ready(rack)))
    assertEquals(emptyList(), vm.ready().groups)
    vm.showRemoved(true)
    val maple = vm.ready().groups.single()
    assertEquals(0, maple.total.pieces)
    assertEquals(listOf("MAP 1"), maple.rows.map { it.piece.label.toString() })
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
