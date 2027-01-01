package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.shop.ShopProfile

/** What some pieces give of a design, and what is left to buy. */
data class CutListPlan(val plan: LumberPlan, val shopping: Shopping)

/**
 * Plans a design's cut list, [parts], from [pieces], as if it were the only board to make. Every
 * screen that says what lumber a design has uses this, so that they agree. [checkStopped] is as for
 * [planLumber].
 */
fun planCutList(
  parts: List<CutPart>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
  checkStopped: () -> Unit = {},
): CutListPlan {
  val plan = planLumber(stripsOf(parts), pieces, profile, checkStopped)
  return CutListPlan(plan, shoppingFor(plan.unplaced, profile))
}
