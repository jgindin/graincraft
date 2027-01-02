package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private val GREEDY_ONLY = SearchBudget(amounts = 0, table = 0, all = 0, pairs = 0, each = 0)

/** The plans of boards as owners make them, from racks as they have them. */
class RealDesignsTest {
  @Test
  fun plansAreAsGoodAsRecorded() {
    assertEquals(emptyList(), changesIn(REAL_PLANS), "see RecordedPlans.kt")
    assertEquals(
      REAL_CASES.map { it.name to it.rack },
      PlanRow.read(RECORDED_PLANS).keys.toList(),
    )
  }

  /**
   * With two of the racks, to save time. The longer search is cut short here, as running out must
   * not depend on the order either.
   */
  @Test
  fun theOrderOfStripsAndPiecesDoesNotMatter() {
    val random = Random(1)
    val some = LONG.copy(longer = 400_000)
    for ((case, quick) in QUICK_PLANS) {
      if (case.rack != "short" && case.rack != "mixed") continue
      val found =
        if (quick.exhaustive) quick else searchLumber(case.strips, case.pieces, case.shop, some)
      val strips = case.strips.shuffled(random)
      val again = searchLumber(strips, case.pieces.shuffled(random), case.shop, some)
      assertEquals(found.plan.pieces, again.plan.pieces, "$case")
      assertEquals(found.plan.unplaced, again.plan.unplaced, "$case")
    }
  }

  @Test
  fun noWoodIsPlannedWorseThanByPlacingOneStripAtATime() {
    var better = 0
    for ((case, found) in REAL_PLANS) {
      val greedy = searchLumber(case.strips, case.pieces, case.shop, GREEDY_ONLY).plan
      for (wood in found.plan.woods()) {
        val compared =
          BEST_LAYOUT_FIRST.compare(
            scoreOf(found.plan.of(wood), case.shop),
            scoreOf(greedy.of(wood), case.shop),
          )
        assertTrue(compared <= 0, "$wood of $case")
        if (compared < 0) better++
      }
    }
    assertTrue(better > REAL_CASES.size / 2, "only $better were better")
  }

  /** The library goes by the quick search where that leaves nothing to find. */
  @Test
  fun lookingLongerOnlyEverFindsSomethingBetter() {
    var better = 0
    for ((case, found) in REAL_PLANS) {
      val quick = QUICK_PLANS.getValue(case)
      if (quick.exhaustive) assertEquals(quick.plan, found.plan, "$case")
      for (wood in found.plan.woods()) {
        val compared =
          BEST_LAYOUT_FIRST.compare(
            scoreOf(found.plan.of(wood), case.shop),
            scoreOf(quick.plan.of(wood), case.shop),
          )
        assertTrue(compared <= 0, "$wood of $case")
        if (compared < 0) better++
      }
    }
    assertTrue(better > 2, "only $better were better")
  }

  /**
   * By trying every strip in every place, which takes a wood of a few strips, and working out the
   * score without the planner, which takes sizes in 64ths.
   */
  @Test
  fun noPlanIsBetterWhereEveryOneCanBeTried() {
    var tried = 0
    for ((case, found) in REAL_PLANS) {
      for (wood in found.plan.woods()) {
        val strips = case.strips.filter { it.woodId == wood }
        val pieces = case.pieces.filter { it.woodId == wood }
        val few = strips.size <= FEW_STRIPS && pieces.size <= FEW_PIECES
        if (!few || strips.any { !it.isIn64ths() } || case.shop.isMetric()) continue
        tried++
        assertEquals(
          bruteForce(strips, pieces, case.shop),
          rulesOf(found.plan.of(wood), case.shop),
          "$wood of $case",
        )
      }
    }
    assertTrue(tried > REAL_CASES.size / 4, "only $tried were tried")
  }

  @Test
  fun whatIsLeftOutCanNotBeBuilt() {
    for ((reason, real) in RealDesigns.notBuildable) {
      assertIs<CompileResult.Failed>(real.compile(), "$reason: ${real.name}")
    }
  }

  private fun StripNeed.isIn64ths() = listOf(width, height, length).all(::isIn64ths)

  private fun ShopProfile.isMetric() = !isIn64ths(kerf)

  private fun isIn64ths(length: Length) =
    length.nanometres % Length.inches(0, 1, 64).nanometres == 0L

  private companion object {
    const val FEW_STRIPS = 3
    const val FEW_PIECES = 12
  }
}
