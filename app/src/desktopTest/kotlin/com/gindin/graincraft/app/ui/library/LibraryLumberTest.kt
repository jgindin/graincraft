package com.gindin.graincraft.app.ui.library

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.fabrication.StockLumber
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.Shopping
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.ToBuy
import com.gindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler

/** What a card says is missing. */
class ShortTextTest {
  private fun short(vararg lines: Pair<StockLumber, Double>) =
    lines.toList().let { all ->
      val toBuy = all.map { (lumber, bf) -> ToBuy(lumber.copy(boardFeet = bf), null, inch(23)) }
      shortText(Shopping(toBuy, all.sumOf { it.second }), PreviewExamples.woods)
    }

  private fun wood(id: String, stock: Nominal? = Nominal.EIGHT_QUARTER) =
    StockLumber(id, stock, 0.0)

  @Test
  fun oneWoodIsNamedWithItsBoardFeet() =
    assertEquals("Short 2.7 BF Hard Maple", short(wood("hard-maple") to 2.725))

  @Test
  fun aWoodInTwoThicknessesIsAddedUpBeforeItIsRounded() =
    assertEquals(
      "Short 2.5 BF Hard Maple",
      short(wood("hard-maple", Nominal.FOUR_QUARTER) to 1.24, wood("hard-maple") to 1.24),
    )

  @Test
  fun twoWoodsAreJoinedByAnd() =
    assertEquals(
      "Short 2.7 BF Hard Maple and 1.3 BF Black Walnut",
      short(wood("hard-maple") to 2.7, wood("black-walnut") to 1.3),
    )

  @Test
  fun moreWoodsAreCounted() =
    assertEquals(
      "Short 5.4 BF in 3 woods",
      short(wood("hard-maple") to 2.7, wood("black-walnut") to 1.3, wood("red-oak") to 1.4),
    )

  @Test
  fun woodThickerThanAnyStockStillHasItsBoardFeet() =
    assertEquals("Short 1.5 BF Hard Maple", short(wood("hard-maple", stock = null) to 1.5))

  @Test
  fun tooLittleToMeasureHasNoNumber() {
    assertEquals("Short some Hard Maple", short(wood("hard-maple") to 0.04))
    assertEquals(
      "Short 2.7 BF Hard Maple and some Black Walnut",
      short(wood("hard-maple") to 2.7, wood("black-walnut") to 0.0),
    )
    assertEquals(
      "Short some of 3 woods",
      short(wood("hard-maple") to 0.0, wood("black-walnut") to 0.0, wood("red-oak") to 0.01),
    )
  }
}

/** Which designs the rack can build, kept to the designs, rack and shop of the moment. */
class LibraryLumberTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val b = PreviewExamples.compile(PreviewExamples.b)

  private class Fixture(compute: CoroutineDispatcher = Dispatchers.Unconfined) {
    val rack = MutableStateFlow<RackLoad?>(ready(PlanLumber.w))
    var profile = ShopProfile()

    /** The cut lists planned, in order. */
    val planned = mutableListOf<List<CutPart>>()
    var whilePlanning: () -> Unit = {}
    val planner =
      LibraryPlanner(rack, { profile }, CoroutineScope(Dispatchers.Unconfined), compute) {
        parts,
        pieces,
        shop ->
        planned += parts
        whilePlanning()
        designLumber(parts, pieces, shop)
      }

    fun list(vararg designs: Pair<String, CompiledDesign?>, shop: ShopProfile = profile) =
      planner.list(designs.map { (id, c) -> LibraryItem(id, id, "", 0, c) }, shop)

    fun lumber(id: String) = planner.lumber.value.getValue(id)

    val ids
      get() = planner.lumber.value.keys
  }

  @Test
  fun aDesignKnowsItsPiecesAndWhatIsMissing() {
    val f = Fixture()
    f.list("a" to a)
    assertEquals(setOf("wal9", "wal14"), f.lumber("a").pieceIds)
    assertEquals(
      "Short 2.7 BF Hard Maple",
      shortText(f.lumber("a").shopping, PreviewExamples.woods),
    )
    assertFalse(f.lumber("a").canBuild)

    f.rack.value = ready(PlanLumber.w + PlanLumber.map2)
    assertTrue(f.lumber("a").canBuild)
  }

  @Test
  fun eachDesignIsPlannedAsIfItWereTheOnlyOne() {
    val f = Fixture()
    f.list("first" to a, "second" to a)
    assertEquals(f.lumber("first"), f.lumber("second"))
  }

  @Test
  fun aDesignThatDoesNotCompileHasNoEntry() {
    val f = Fixture()
    f.list("a" to a, "broken" to null)
    assertEquals(setOf("a"), f.ids)
  }

  @Test
  fun aRemovedPieceIsNotPlannedFrom() {
    val f = Fixture()
    f.list("a" to a)
    val rack = (f.rack.value as RackLoad.Ready).rack
    f.rack.value = RackLoad.Ready(rack.remove("wal9", RemovalReason.USED, "", 42L))
    assertEquals(setOf("wal14"), f.lumber("a").pieceIds)
  }

  @Test
  fun withNoLumberOrALockedRackThereIsNothing() {
    for (none in listOf(ready(emptyList()), RackLoad.Newer, RackLoad.Unreadable("rack.json"))) {
      val f = Fixture()
      f.list("a" to a)
      assertTrue(f.planner.hasLumber.value)

      f.rack.value = none

      assertEquals(emptySet(), f.ids)
      assertFalse(f.planner.hasLumber.value)
      assertEquals(1, f.planned.size)
    }
  }

  /** Each change is made with planning held up, so only what was known before can show. */
  private fun afterAChange(change: Fixture.() -> Unit): Set<String> {
    val scheduler = TestCoroutineScheduler()
    val f = Fixture(StandardTestDispatcher(scheduler))
    f.list("a" to a, "b" to b)
    scheduler.runCurrent()
    assertEquals(setOf("a", "b"), f.ids)
    f.change()
    return f.ids.toSet()
  }

  @Test
  fun aResultGoesAtOnceWithWhatItWasMadeFrom() {
    assertEquals(emptySet(), afterAChange { rack.value = ready(listOf(PlanLumber.wal14)) })
    assertEquals(setOf("b"), afterAChange { list("a" to b, "b" to b) })
    assertEquals(setOf("b"), afterAChange { list("b" to b) })
    assertEquals(setOf("b"), afterAChange { list("a" to null, "b" to b) })
    val wider = ShopProfile(roughEdgeAllowance = inch(0, 1, 2))
    assertEquals(
      emptySet(),
      afterAChange {
        profile = wider
        list("a" to a, "b" to b)
      },
    )
  }

  @Test
  fun aNewShopProfileTakesTheResultsAwayUntilTheDesignsAreCompiledWithIt() {
    val f = Fixture()
    f.list("a" to a)

    f.profile = ShopProfile(kerf = inch(0, 1, 4))
    f.planner.inputsChanged()
    assertEquals(emptySet(), f.ids)

    // A listing that began before the change is no better.
    f.list("a" to a, shop = ShopProfile())
    assertEquals(emptySet(), f.ids)

    f.profile = ShopProfile()
    f.planner.inputsChanged()
    assertEquals(setOf("a"), f.ids)
  }

  @Test
  fun listingTheSameDesignsAgainKeepsTheirResults() {
    assertEquals(
      setOf("a", "b"),
      afterAChange { list("a" to PreviewExamples.compile(PreviewExamples.a), "b" to b) },
    )
    val f = Fixture()
    f.list("a" to a)
    f.list("a" to PreviewExamples.compile(PreviewExamples.a), "b" to b)
    assertEquals(listOf(a.cutList, b.cutList), f.planned)
  }

  @Test
  fun aNewRackAbandonsThePlanningUnderWay() {
    val scheduler = TestCoroutineScheduler()
    val f = Fixture(StandardTestDispatcher(scheduler))
    f.whilePlanning = {
      f.whilePlanning = {}
      f.rack.value = ready(listOf(PlanLumber.wal14))
    }
    f.list("a" to a, "b" to b)
    scheduler.runCurrent()

    assertEquals(listOf(a.cutList, a.cutList, b.cutList), f.planned)
    assertEquals(setOf("wal14"), f.lumber("a").pieceIds)
  }
}

private fun ready(pieces: List<StockPiece>) = RackLoad.Ready(Rack(pieces))
