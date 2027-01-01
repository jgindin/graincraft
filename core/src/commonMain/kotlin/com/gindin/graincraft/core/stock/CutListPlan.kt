package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.shop.ShopProfile

/**
 * What some pieces give of a design, and what is left to buy.
 *
 * @property isBest whether no layout is better. Nothing shown says so.
 */
data class CutListPlan(val plan: LumberPlan, val shopping: Shopping, val isBest: Boolean) {
  /** Whether looking longer can't change what there is to buy. */
  val isSettled: Boolean
    get() = isBest || plan.unplaced.isEmpty()
}

/**
 * Plans a design's cut list, [parts], from [pieces], as if it were the only board to make. Every
 * screen that says what lumber a design has uses this, so that they agree. It can take seconds.
 *
 * @param trying told of each piece when the search gets to it, and again when it comes back to it:
 *   far more often than anyone can read.
 * @param checkStopped as for [planLumber].
 */
fun planCutList(
  parts: List<CutPart>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
  trying: (StockPiece) -> Unit = {},
  checkStopped: () -> Unit = {},
): CutListPlan = plan(parts, pieces, profile, LONG, PlanWatch(trying, checkStopped))

/**
 * [planCutList] without the longer search, in under a second. Where it [CutListPlan.isBest] the two
 * give the same plan. Otherwise the longer one may use less wood and place more strips, never
 * fewer.
 */
fun planCutListQuickly(
  parts: List<CutPart>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
  checkStopped: () -> Unit = {},
): CutListPlan = plan(parts, pieces, profile, QUICK, PlanWatch({}, checkStopped))

private fun plan(
  parts: List<CutPart>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
  budget: SearchBudget,
  watch: PlanWatch,
): CutListPlan {
  val found = searchLumber(stripsOf(parts), pieces, profile, budget, watch)
  return CutListPlan(found.plan, shoppingFor(found.plan.unplaced, profile), found.exhaustive)
}
