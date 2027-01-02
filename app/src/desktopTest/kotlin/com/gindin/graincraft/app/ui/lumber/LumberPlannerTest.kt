package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.planStripsQuickly
import com.gindin.graincraft.core.stock.stripsOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** One plan of a board for the whole app, searched for once. */
@OptIn(ExperimentalCoroutinesApi::class)
class LumberPlannerTest {
  private val parts = stripsOf(PreviewExamples.compile(PreviewExamples.a).cutList)
  private val others = stripsOf(PreviewExamples.compile(PreviewExamples.b).cutList)
  private val shop = ShopProfile()
  private val w = PlanLumber.w

  private class Counted(best: Boolean) {
    val quick = mutableListOf<List<StripNeed>>()
    val full = mutableListOf<List<StripNeed>>()
    val planner =
      LumberPlanner(
        quick = { parts, pieces, shop ->
          quick += parts
          planStripsQuickly(parts, pieces, shop).copy(isBest = best)
        },
        full = { parts, pieces, shop, trying ->
          full += parts
          planWhileWanted(parts, pieces, shop, trying)
        },
      )
  }

  @Test
  fun aPlanIsSearchedForOnce() = runTest {
    val made = Counted(best = false)
    val first = made.planner.plan(parts, w, shop)

    // Equal inputs, as another compile of the same design has.
    val again = stripsOf(PreviewExamples.compile(PreviewExamples.a).cutList)
    assertSame(first, made.planner.plan(again, w.toList(), shop.copy()))
    assertSame(first, made.planner.quickPlan(parts, w, shop))
    assertEquals(1, made.full.size)
    assertEquals(0, made.quick.size)
  }

  @Test
  fun anythingThePlanIsMadeFromMakesItAnother() = runTest {
    val made = Counted(best = false)
    made.planner.plan(parts, w, shop)
    made.planner.plan(others, w, shop)
    made.planner.plan(parts, w.take(1), shop)
    made.planner.plan(parts, w, ShopProfile(kerf = inch(0, 1, 4)))
    assertEquals(4, made.full.size)
  }

  @Test
  fun aQuickPlanIsTheFinishedOneOnlyWhenItIsTheBest() = runTest {
    for (best in listOf(true, false)) {
      val made = Counted(best)
      made.planner.quickPlan(parts, w, shop)
      made.planner.plan(parts, w, shop)
      assertEquals(if (best) 0 else 1, made.full.size)
    }
  }

  @Test
  fun thePlanNotUsedForLongestIsForgotten() = runTest {
    val made = Counted(best = false)
    fun shop(n: Int) = ShopProfile(roughEdgeAllowance = inch(0, n, 64))
    for (n in 1..50) made.planner.plan(parts, w, shop(n))
    made.planner.plan(parts, w, shop(1))
    made.planner.plan(parts, w, shop(51))
    assertEquals(51, made.full.size)

    made.planner.plan(parts, w, shop(1))
    assertEquals(51, made.full.size)
    made.planner.plan(parts, w, shop(2))
    assertEquals(52, made.full.size)
  }

  @Test
  fun twoWhoWantTheSamePlanShareItsSearch() = runTest {
    val search = HeldSearch()
    val heard = List(2) { mutableListOf<String>() }
    val plans = heard.map { ids ->
      async { search.planner.plan(parts, w, shop) { ids += it.id } }.also { runCurrent() }
    }
    search.goOn(w.size)

    assertSame(plans[0].await(), plans[1].await())
    assertEquals(1, search.searches)
    assertEquals(w.map { it.id }, heard[0])
    assertEquals(w.drop(1).map { it.id }, heard[1], "from when it joined")
  }

  /** As when a board is closed while its packet is being made. */
  @Test
  fun aSearchThatIsGivenUpGoesOnForWhoeverStillWants() = runTest {
    val search = HeldSearch()
    val leaving = async { search.planner.plan(parts, w, shop) }
    runCurrent()
    val staying = async { search.planner.plan(parts, w, shop) }
    runCurrent()

    leaving.cancel()
    runCurrent()
    assertFalse(staying.isCompleted)
    search.goOn(w.size)

    assertTrue(staying.await().plan.pieces.isNotEmpty())
    assertEquals(2, search.searches)
  }
}
