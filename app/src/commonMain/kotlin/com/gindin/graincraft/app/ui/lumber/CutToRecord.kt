package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.BuildPiece
import com.gindin.graincraft.core.stock.LabelledLeftovers
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.leftoversOf
import com.gindin.graincraft.core.stock.planOf

/**
 * A piece that a board holds, as its cuts are about to be recorded.
 *
 * @property claim what the board was to take from it. It is the plan the board is held to, also
 *   when the design has changed since, as the piece may have been cut before that.
 * @property leftovers what the plan says is left of it, with the labels its steps name.
 * @property strips those it was to give, by their letters.
 */
internal class CutToRecord(
  val piece: StockPiece,
  val claim: BuildPiece,
  val buildId: String,
  val leftovers: LabelledLeftovers,
  val strips: List<StripNeed>,
) {
  /** False once the piece or the board's claim on it is another, as after a sync. */
  fun standsIn(rack: Rack): Boolean {
    val now = rack.pieces.find { it.id == piece.id }
    val holder = rack.claims()[piece.id]
    return now?.removed == null &&
      now?.size == piece.size &&
      holder?.id == buildId &&
      holder.pieces[piece.id] == claim
  }
}

/** What to record of a piece, or null when no board holds it or it is gone. */
internal fun Rack.cutToRecord(pieceId: String, profile: ShopProfile): CutToRecord? {
  val build = claims()[pieceId]
  val planned = build?.let(::planOf)?.pieces?.find { !it.cut && it.piece.id == pieceId }
  if (build == null || planned == null || planned.piece.removed != null) return null
  val given = planned.gives.map { it.stripId }.toSet()
  return CutToRecord(
    planned.piece,
    build.pieces.getValue(pieceId),
    build.id,
    leftoversOf(planned, profile),
    build.strips.filter { it.id in given }.sortedBy { it.id },
  )
}
