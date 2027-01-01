package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.core.stock.BoardBuild
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.missing

/**
 * A piece that a board in progress held and doesn't any more, though nobody released it here.
 *
 * @property wentTo the board that has it now, when it is known and that is the [reason].
 */
class LostClaim(
  val pieceId: String,
  val label: PieceLabel,
  val reason: LostReason,
  val wentTo: String?,
)

/**
 * The claims [build] lost for a reason the owner may not know of. They are told of only while the
 * strips they were to give are still missing, and a removed piece only until it is put back.
 */
internal fun Board.lostClaims(build: BoardBuild): List<LostClaim> {
  val missing = build.missing().map { it.id }.toSet()
  return rack.pieces.mapNotNull { piece ->
    val claim = build.pieces[piece.id]
    val reason = claim?.lost
    val wanted = claim?.sections.orEmpty().any { s -> s.strips.any { it.stripId in missing } }
    val told =
      when (reason) {
        null,
        LostReason.RELEASED -> false
        LostReason.REMOVED -> piece.removed != null
        LostReason.CLAIMED_ELSEWHERE,
        LostReason.CHANGED -> true
      }
    if (reason == null || !told || !wanted) null
    else LostClaim(piece.id, piece.label, reason, takerOf(piece.id, build))
  }
}

/** The name of the board that holds a piece now, or cut it. */
private fun Board.takerOf(pieceId: String, loser: BoardBuild): String? {
  val holder = rack.claims()[pieceId]
  val cutFor = rack.builds.filter { b -> b.cuts.any { it.pieceId == pieceId } }
  return (listOfNotNull(holder) + cutFor).firstOrNull { it.id != loser.id }?.let(::nameOf)
}

internal fun lostText(claim: LostClaim): String =
  when (claim.reason) {
    LostReason.CLAIMED_ELSEWHERE ->
      "${claim.label} went to ${claim.wentTo ?: "another board"}, which was started first."
    LostReason.CHANGED -> "${claim.label} has changed, and its strips no longer fit."
    LostReason.REMOVED,
    LostReason.RELEASED -> "${claim.label} is no longer in your lumber."
  }
