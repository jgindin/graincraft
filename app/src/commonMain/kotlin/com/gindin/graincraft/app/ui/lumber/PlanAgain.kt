package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.core.stock.BoardBuild
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.changeStrips
import com.gindin.graincraft.core.stock.claim
import com.gindin.graincraft.core.stock.missing
import com.gindin.graincraft.core.stock.unclaimed

/**
 * The plan for the strips [build] would still miss as the design is now. It is made on a copy of
 * the rack where the board's claims are released, because it can take seconds and the rack itself
 * changes only at the end.
 */
internal suspend fun LumberPlanner.planAgain(
  board: Board,
  build: BoardBuild,
  trying: (StockPiece) -> Unit,
): LumberPlan {
  val copy = board.rack.changeStrips(build.id, board.strips)
  val missing = copy.builds.single { it.id == build.id }.missing()
  return plan(missing, copy.unclaimed(), board.profile, trying).plan
}

/** Releases what [build] holds and claims [plan], in the rack as it is now. */
internal fun Rack.claimAgain(
  board: Board,
  build: BoardBuild,
  plan: LumberPlan,
  nowMillis: Long,
): Rack = changeStrips(build.id, board.strips).claim(build.id, plan, nowMillis)
