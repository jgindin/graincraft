package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.ui.rack.CutForm
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.BuildPiece
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.leftoversOf
import com.gindin.graincraft.core.stock.nextChildren
import com.gindin.graincraft.core.stock.planOf
import com.gindin.graincraft.core.stock.stockThickness

/**
 * A piece that a board holds, as its cuts are about to be recorded.
 *
 * @property claim what the board was to take from it. It is the plan the board is held to, also
 *   when the design has changed since, as the piece may have been cut before that.
 * @property form what the owner says came out of it, which starts as what the plan says. It is kept
 *   here, and not by the dialog, because Android builds the screen afresh when the phone turns
 *   dark, and a spoiled strip would then come back as good.
 */
internal class CutToRecord(
  val piece: StockPiece,
  val claim: BuildPiece,
  val buildId: String,
  val form: CutForm,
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

  /** What recording the [form] in [rack] would label, or null when the piece isn't there. */
  fun labelsIn(rack: Rack): CutLabels? =
    rack.pieces
      .find { it.id == piece.id }
      ?.let { CutLabels(it.label, rack.nextChildren(it.label, form.kept.size)) }
}

/** The labels of a piece, which its end keeps, and of the [leftovers] cut from it, in order. */
internal data class CutLabels(val piece: PieceLabel, val leftovers: List<PieceLabel>)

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
    CutForm(
      planned.piece,
      leftoversOf(planned, profile),
      build.strips.filter { it.id in given }.sortedBy { it.id },
      planned.piece.size.stockThickness(profile),
    ),
  )
}
