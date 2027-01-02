package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile

/**
 * What some pieces give of a board, and what is left to buy.
 *
 * @property isBest whether no layout is better. Nothing shown says so.
 */
data class CutListPlan(val plan: LumberPlan, val shopping: Shopping, val isBest: Boolean) {
  /** Whether looking longer can't change what there is to buy. */
  val isSettled: Boolean
    get() = isBest || plan.unplaced.isEmpty()
}

/**
 * Plans a board's [strips] from [pieces]. They are all of a design's, by [stripsOf], or those that
 * a board in progress is still missing. Every screen that says what lumber a board has uses this,
 * so that they agree. It can take seconds.
 *
 * @param trying told of each piece when the search gets to it, and again when it comes back to it:
 *   far more often than anyone can read.
 * @param checkStopped as for [planLumber].
 */
fun planStrips(
  strips: List<StripNeed>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
  trying: (StockPiece) -> Unit = {},
  checkStopped: () -> Unit = {},
): CutListPlan = plan(strips, pieces, profile, LONG, PlanWatch(trying, checkStopped))

/**
 * [planStrips] without the longer search, in under a second. Where it [CutListPlan.isBest] the two
 * give the same plan. Otherwise the longer one may use less wood and place more strips, never
 * fewer.
 */
fun planStripsQuickly(
  strips: List<StripNeed>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
  checkStopped: () -> Unit = {},
): CutListPlan = plan(strips, pieces, profile, QUICK, PlanWatch({}, checkStopped))

private fun plan(
  strips: List<StripNeed>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
  budget: SearchBudget,
  watch: PlanWatch,
): CutListPlan {
  val found = searchLumber(strips, pieces, profile, budget, watch)
  return CutListPlan(found.plan, shoppingFor(found.plan.unplaced, profile), found.exhaustive)
}
