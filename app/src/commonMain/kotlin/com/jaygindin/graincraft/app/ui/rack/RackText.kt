package com.jaygindin.graincraft.app.ui.rack

import com.jaygindin.graincraft.core.stock.PieceSize
import com.jaygindin.graincraft.core.stock.PieceThickness
import com.jaygindin.graincraft.core.stock.RemovalReason
import com.jaygindin.graincraft.core.stock.StockPiece
import com.jaygindin.graincraft.core.stock.Verdict
import com.jaygindin.graincraft.core.units.UnitFormatter

private const val CENTS = 100

/** Hundredths as `12.37`; prices carry no currency, as the owner types them. */
internal fun formatMoney(hundredths: Long): String =
  "${hundredths / CENTS}.${(hundredths % CENTS).toString().padStart(2, '0')}"

/** `4/4 × 6-1/4" × 30"` for a rough piece, `13/16" × 2-1/2" × 20"` for a surfaced one. */
internal fun PieceSize.text(f: UnitFormatter): String {
  val t =
    when (val t = thickness) {
      is PieceThickness.Rough -> "${t.nominal.quarters}/4"
      is PieceThickness.Surfaced -> f.format(t.thickness)
    }
  return "$t × ${f.format(width)} × ${f.format(length)}"
}

/** The verdict in a few words, for the mark on a row. */
internal fun Verdict.label(): String =
  when (this) {
    Verdict.WORTH_KEEPING -> "Worth keeping"
    Verdict.SHORT -> "Usable, but shorter than you keep"
    Verdict.NOT_FOR_CUTTING_BOARDS -> "No cutting board should use it"
    Verdict.NO_BOARD_CAN_USE -> "No board can use it"
    Verdict.NOT_WORTH_KEEPING -> "Not worth keeping"
  }

internal fun RemovalReason.label(): String =
  when (this) {
    RemovalReason.USED -> "Used"
    RemovalReason.DISCARDED -> "Discarded"
    RemovalReason.MISTAKE -> "Entered by mistake"
  }

/** True when a board in the rack still has an earlier label pencilled on it. */
internal val StockPiece.toRelabel: Boolean
  get() = relabelFrom != null && removed == null

/** `WAL 15 is now WAL 17`, for a piece [toRelabel]. */
internal fun StockPiece.relabelText(): String = "$relabelFrom is now $label"

internal fun pieces(n: Int): String = if (n == 1) "1 piece" else "$n pieces"

/** A test tag suffix for a label: `WAL 4.1` is `WAL_4.1`. */
internal fun tagOf(label: Any): String = label.toString().replace(' ', '_')
