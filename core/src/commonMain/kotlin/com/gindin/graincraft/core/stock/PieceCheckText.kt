package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.fabrication.LENGTH_RANGE
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Rating

/** The check's first line, which says what to do with the piece. */
fun PieceCheck.headline(f: UnitFormatter): String =
  when (verdict) {
    Verdict.WORTH_KEEPING -> "Worth keeping. Good for:"
    Verdict.SHORT ->
      "Usable, but shorter than the ${f.format(shortestWorthKeeping)} you keep. Good for:"
    Verdict.NOT_FOR_CUTTING_BOARDS -> "No cutting board should use it:"
    Verdict.NO_BOARD_CAN_USE -> "No board can use it:"
    Verdict.NOT_WORTH_KEEPING -> "Not worth keeping:"
  }

/**
 * The lines under the headline: one per usable kind when any kind can use a piece worth keeping,
 * otherwise its reasons, each said once. `woodName` is null when the piece's wood is unknown.
 */
fun PieceCheck.lines(woodName: String?, f: UnitFormatter): List<String> =
  when {
    widthIsOnlyReason -> listOf("Narrower than ${f.format(NARROWEST_WORTH_KEEPING)}.")
    fits.any { it is KindFit.Fits } ->
      fits.filterIsInstance<KindFit.Fits>().map { it.text(woodName, f) } +
        listOfNotNull("Wood unknown: rating not checked.".takeIf { woodName == null })
    else ->
      fits.map { it.text(woodName, f) }.distinct() +
        listOfNotNull(
          "Lower Minimum panel length in Shop to use it."
            .takeIf {
              verdict == Verdict.NO_BOARD_CAN_USE && lengthIsOnlyReason
            },
        )
  }

/** One kind's line: what it can make of the piece, or why it can't use it. */
fun KindFit.text(woodName: String?, f: UnitFormatter): String =
  when (this) {
    is KindFit.Fits -> fitLine(this, woodName, f)
    is KindFit.Fails -> failureLine(reason, mode, f)
  }

private fun fitLine(fit: KindFit.Fits, woodName: String?, f: UnitFormatter): String {
  val size =
    when (fit.mode) {
      GrainMode.EDGE_GRAIN ->
        "Edge grain: strips up to ${f.format(fit.stripWidth)} wide, boards up to " +
          "${f.format(fit.boardThickness!!)} thick and ${f.format(fit.boardLength!!)} long"
      GrainMode.FACE_GRAIN ->
        "Face grain: boards up to ${f.format(fit.boardThickness!!)} thick, strips up to " +
          "${f.format(fit.stripWidth)} wide and ${f.format(fit.boardLength!!)} long"
      GrainMode.END_GRAIN ->
        "End grain: panel strips up to ${f.format(fit.stripWidth)} × ${f.format(fit.stripHeight!!)}"
    }
  val kind = fit.mode.kindName()
  val rating =
    when (fit.rating) {
      Rating.CAUTION -> " — use $woodName with care for $kind"
      Rating.NOT_SUITABLE -> " — $woodName is not recommended for $kind"
      Rating.RECOMMENDED,
      null -> ""
    }
  return "$size$rating."
}

private fun failureLine(reason: FitFailure, mode: GrainMode, f: UnitFormatter): String =
  when (reason) {
    is FitFailure.TooShort ->
      "Too short: parts are milled at least ${f.format(reason.minPanelLength)} long."
    is FitFailure.BoardTooShort ->
      "Edge and face grain: too short for a ${f.format(LENGTH_RANGE.start)} board after the " +
        "${f.format(reason.endTrim)} end trim."
    is FitFailure.EdgeTooNarrow ->
      "Edge grain: too narrow. A strip stands on edge, so the thinnest board needs " +
        "${f.format(reason.needed)} of width" +
        (if (reason.afterRoughAllowance) ", after the rough edge allowance." else ".")
    is FitFailure.FaceTooThin ->
      "Face grain: too thin. The thinnest board needs ${f.format(reason.needed)} of thickness."
    is FitFailure.EndTooSmall ->
      "${mode.kindName().replaceFirstChar { it.uppercase() }}: too small. The smallest " +
        "end-grain strip is ${f.format(reason.larger)} × ${f.format(reason.smaller)}."
  }

private fun GrainMode.kindName(): String =
  when (this) {
    GrainMode.EDGE_GRAIN -> "edge grain"
    GrainMode.FACE_GRAIN -> "face grain"
    GrainMode.END_GRAIN -> "end grain"
  }
