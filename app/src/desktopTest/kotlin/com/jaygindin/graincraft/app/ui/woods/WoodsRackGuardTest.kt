package com.jaygindin.graincraft.app.ui.woods

import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.core.stock.NewPiece
import com.jaygindin.graincraft.core.stock.PieceSize
import com.jaygindin.graincraft.core.stock.PieceThickness
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.RemovalReason
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.PoreType
import com.jaygindin.graincraft.core.wood.Rgb
import com.jaygindin.graincraft.core.wood.WoodSpecies
import com.jaygindin.graincraft.core.wood.derivedTones
import com.jaygindin.graincraft.core.wood.rateCustomWood
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Deleting a custom wood is refused while pieces in the rack use it. */
@OptIn(ExperimentalCoroutinesApi::class)
class WoodsRackGuardTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private fun custom(id: String, janka: Int = 1200): WoodSpecies {
    val base = Rgb.hex("#8A5A3C")
    return WoodSpecies(
      id = id,
      name = "Mystery $id",
      botanicalName = "Custom",
      jankaLbf = janka,
      raw = derivedTones(base),
      oiled = derivedTones(base),
      poreType = PoreType.DIFFUSE,
      oily = false,
      bleedsColor = false,
      irritant = false,
      suitability = rateCustomWood(janka, PoreType.DIFFUSE, oily = false, irritant = false),
      notes = emptyList(),
      custom = true,
    )
  }

  private val board =
    PieceSize(PieceThickness.Surfaced(Length.inches(1)), Length.inches(3), Length.inches(20))

  private fun rackWith(woodId: String, count: Int): Rack {
    var n = 0
    return Rack()
      .withCustomCode(woodId, "MYST")
      .add(NewPiece(woodId, board), count, { "p${++n}" }, 1)
  }

  @Test
  fun cannotDeleteCustomWoodInRack() = runTest {
    val platform = FakePlatform()
    val vm = WoodsViewModel(platform.store)
    vm.saveCustom(custom("custom-1"))
    platform.store.rack = RackLoad.Ready(rackWith("custom-1", 1))

    assertEquals("1 piece in your rack is this wood.", vm.deleteBlockedReason("custom-1"))
    vm.deleteCustom("custom-1")
    assertEquals(listOf("custom-1"), vm.woods.value.customs.map { it.id })

    platform.store.rack = RackLoad.Ready(rackWith("custom-1", 3))
    assertEquals("3 pieces in your rack are this wood.", vm.deleteBlockedReason("custom-1"))
  }

  @Test
  fun removedPiecesDoNotBlockDeleting() = runTest {
    val platform = FakePlatform()
    val vm = WoodsViewModel(platform.store)
    vm.saveCustom(custom("custom-1"))
    val rack = rackWith("custom-1", 1)
    platform.store.rack = RackLoad.Ready(rack.remove("p1", RemovalReason.USED, "", 2))

    assertNull(vm.deleteBlockedReason("custom-1"))
    vm.deleteCustom("custom-1")
    assertTrue(vm.woods.value.customs.isEmpty())
  }

  @Test
  fun anUnreadableRackBlocksDeleting() = runTest {
    val platform = FakePlatform()
    val vm = WoodsViewModel(platform.store)
    vm.saveCustom(custom("custom-1"))
    val reason = "Your rack can't be read, so this wood can't be checked."
    platform.store.rack = RackLoad.Newer
    assertEquals(reason, vm.deleteBlockedReason("custom-1"))
    platform.store.rack = RackLoad.Unreadable("rack.json")
    assertEquals(reason, vm.deleteBlockedReason("custom-1"))
    vm.deleteCustom("custom-1")
    assertEquals(listOf("custom-1"), vm.woods.value.customs.map { it.id })
  }
}
