package com.gindin.graincraft.app.ui.library

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.lumber.HeldSearch
import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.fabrication.StockLumber
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.CutListPlan
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.Shopping
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.ToBuy
import com.gindin.graincraft.core.stock.planStripsQuickly
import com.gindin.graincraft.core.stock.stripsOf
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

private typealias PlanParts =
  suspend (List<StripNeed>, List<StockPiece>, ShopProfile) -> CutListPlan

/** Which designs the rack can build, kept to the designs, rack and shop of the moment. */
class LibraryLumberTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val b = PreviewExamples.compile(PreviewExamples.b)

  private class Fixture(compute: CoroutineDispatcher = Dispatchers.Unconfined) {
    val rack = MutableStateFlow<RackLoad?>(ready(PlanLumber.w))
    var profile = ShopProfile()

    /** The cut lists planned, in order. */
    val planned = mutableListOf<List<StripNeed>>()
    var whilePlanning: () -> Unit = {}
    var quick: PlanParts = { parts, pieces, shop -> planStripsQuickly(parts, pieces, shop) }
    var full: PlanParts = { _, _, _ -> error("the quick search settles these") }
    val planner =
      LibraryPlanner(
        rack,
        { profile },
        CoroutineScope(Dispatchers.Unconfined),
        compute,
        LumberPlanner(
          quick = { parts, pieces, shop ->
            planned += parts
            whilePlanning()
            quick(parts, pieces, shop)
          },
          full = { parts, pieces, shop, _ -> full(parts, pieces, shop) },
        ),
      )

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
    assertEquals(listOf(stripsOf(a.cutList), stripsOf(b.cutList)), f.planned)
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

    assertEquals(listOf(stripsOf(a.cutList), stripsOf(a.cutList), stripsOf(b.cutList)), f.planned)
    assertEquals(setOf("wal14"), f.lumber("a").pieceIds)
  }
}

/** What the library says while the quick search may have missed a layout that places more. */
class LibraryLooksLongerTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val b = PreviewExamples.compile(PreviewExamples.b)
  private val time = TestCoroutineScheduler()
  private val search = HeldSearch()

  /** Example A has all it needs, but the quick search doesn't see that. */
  private val blind =
    LumberPlanner(
      quick = { parts, _, shop ->
        planStripsQuickly(parts, emptyList(), shop).copy(isBest = false)
      },
      full = { parts, pieces, shop, trying -> search.planner.plan(parts, pieces, shop, trying) },
    )

  private fun library(planner: LumberPlanner, vararg designs: Pair<String, CompiledDesign>) =
    LibraryPlanner(
        MutableStateFlow(ready(ENOUGH)),
        { ShopProfile() },
        CoroutineScope(Dispatchers.Unconfined),
        StandardTestDispatcher(time),
        planner,
      )
      .also { library ->
        library.list(designs.map { (id, c) -> LibraryItem(id, id, "", 0, c) }, ShopProfile())
        time.runCurrent()
      }

  private fun LibraryPlanner.canBuild() = lumber.value.mapValues { it.value.canBuild }

  @Test
  fun nothingIsSaidToBeShortUntilTheLongerSearchIsDone() {
    val library = library(blind, "a" to a)
    assertEquals(emptyMap(), library.canBuild())

    search.goOn(ENOUGH.size)
    time.runCurrent()

    assertEquals(mapOf("a" to true), library.canBuild())
  }

  @Test
  fun oneDesignIsSearchedAtATimeAndShowsAtOnce() {
    val library = library(blind, "a" to a, "b" to b)
    assertEquals(1, search.searches)

    search.goOn(ENOUGH.size)
    time.runCurrent()

    assertEquals(setOf("a"), library.lumber.value.keys)
    assertEquals(2, search.searches)
    search.goOn(ENOUGH.size)
    time.runCurrent()
    assertEquals(setOf("a", "b"), library.lumber.value.keys)
  }

  @Test
  fun listingTheSameDesignsAgainGoesOnWithTheSearch() {
    val library = library(blind, "a" to a)
    val again = LibraryItem("a", "a", "", 0, PreviewExamples.compile(PreviewExamples.a))
    library.list(listOf(again), ShopProfile())
    search.goOn(ENOUGH.size)
    time.runCurrent()
    assertEquals(mapOf("a" to true), library.canBuild())
    assertEquals(1, search.searches)
  }

  /** The quick plan of a design that has its lumber says all that a card does. */
  @Test
  fun aDesignThatCanBeBuiltNeedsNoLongerSearch() {
    val library = library(search.planner, "a" to a)
    assertEquals(mapOf("a" to true), library.canBuild())
    assertEquals(0, search.searches)
  }
}

/** Walnut and maple enough for every design here. */
private val ENOUGH = PlanLumber.w + PlanLumber.wal14.copy(id = "more") + PlanLumber.map2

private fun ready(pieces: List<StockPiece>) = RackLoad.Ready(Rack(pieces))
