package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.core.stock.BoardBuild
import com.gindin.graincraft.core.stock.BuildPiece
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.missing

/**
 * A piece that a board in progress held and doesn't any more, though nobody released it here.
 *
 * @property wentTo the board that has it now, when it is known.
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
    else {
      val taker = takerOf(piece.id, claim, build)
      // Who has it says more than that it was cut, which is all that two devices' records tell.
      val went = taker?.startedBefore(build) == true
      val why = if (went) LostReason.CLAIMED_ELSEWHERE else reason
      LostClaim(piece.id, piece.label, why, taker?.let(::nameOf))
    }
  }
}

/**
 * The board that holds a piece now, or else the one that has cut it since [claim]. Every cut of a
 * piece has a later time than the one before, whatever the clock says, so the cut that was there
 * when the piece was claimed tells which came after. Null when two boards cut it since then, as
 * nothing tells which of them took it.
 */
private fun Board.takerOf(pieceId: String, claim: BuildPiece, loser: BoardBuild): BoardBuild? {
  val before = claim.pieceCutAtMillis
  val cutFor =
    rack.builds.filter { build ->
      build.id != loser.id &&
        build.cuts.any { it.pieceId == pieceId && (before == null || it.cutAtMillis > before) }
    }
  return rack.claims()[pieceId] ?: cutFor.singleOrNull()
}

internal fun lostText(claim: LostClaim): String =
  when (claim.reason) {
    LostReason.CLAIMED_ELSEWHERE ->
      "${claim.label} went to ${claim.wentTo ?: "another board"}, which was started first."
    LostReason.CHANGED -> "${claim.label} has changed, and its strips no longer fit."
    LostReason.REMOVED,
    LostReason.RELEASED -> "${claim.label} is no longer in your lumber."
  }
