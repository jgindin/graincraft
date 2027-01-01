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
  /** Each plan can be cut, scores what is recorded for it, and is the same in any order. */
  @Test
  fun plansAreAsGoodAsRecorded() {
    val recorded = PlanRow.read(RECORDED_PLANS)
    val changes = mutableListOf<String>()
    for ((case, found) in REAL_PLANS) {
      assertCanBeCut(found.plan, case.pieces, case.shop)
      val row = PlanRow.of(case, found)
      val before = recorded[case.name to case.rack]
      if (row.toString() == before.toString()) continue
      val change = before?.let(row::comparedTo) ?: 0
      val how = if (change < 0) "better" else if (change > 0) "WORSE" else "changed"
      changes += "$how: $row\n  was: $before"
    }
    assertEquals(emptyList(), changes, "see RecordedPlans.kt")
    assertEquals(REAL_CASES.map { it.name to it.rack }, recorded.keys.toList())
  }

  @Test
  fun theOrderOfStripsAndPiecesDoesNotMatter() {
    val random = Random(1)
    for ((case, found) in REAL_PLANS) {
      val again = planLumber(case.strips.shuffled(random), case.pieces.shuffled(random), case.shop)
      assertEquals(found.plan.pieces, again.pieces, "$case")
      assertEquals(found.plan.unplaced, again.unplaced, "$case")
    }
  }

  @Test
  fun noWoodIsPlannedWorseThanByPlacingOneStripAtATime() {
    var better = 0
    for ((case, found) in REAL_PLANS) {
      val greedy = searchLumber(case.strips, case.pieces, case.shop, GREEDY_ONLY).plan
      for (wood in case.woods()) {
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

  /**
   * By trying every strip in every place, which takes a wood of a few strips, and working out the
   * score without the planner, which takes sizes in 64ths.
   */
  @Test
  fun noPlanIsBetterWhereEveryOneCanBeTried() {
    var tried = 0
    for ((case, found) in REAL_PLANS) {
      for (wood in case.woods()) {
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

  private fun RealCase.woods() = strips.map { it.woodId }.distinct()

  private fun LumberPlan.of(wood: String) =
    LumberPlan(
      strips.filter { it.woodId == wood },
      pieces.filter { it.piece.woodId == wood },
      unplaced.filter { it.woodId == wood },
    )

  private companion object {
    const val FEW_STRIPS = 3
    const val FEW_PIECES = 12
  }
}
