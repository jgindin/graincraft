package com.gindin.graincraft.core.audit

import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.recipe.View
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter

/** Wider boards are sold, but few yards have them in every wood and thickness. */
private val WIDE_LUMBER = Length.inches(12)

/**
 * Warnings about end-grain [parts] ripped wider than lumber usually is: a tumbling cubes blank,
 * which grows with the board, and a strip that neighbouring cells of one wood merge into. A
 * face-grain board that wide has its own warning, about cupping.
 */
internal fun auditLumberWidth(
  view: View,
  parts: List<CutPart>,
  formatter: UnitFormatter,
): List<Issue> {
  if (view != View.END_GRAIN_FACE) return emptyList()
  val (blanks, strips) = parts.filter { it.ripWidth > WIDE_LUMBER }.partition { it.bevel != null }
  return listOfNotNull(
    tooWide(
      blanks,
      "The bevel blanks are wider than most lumber.",
      "Rip the pieces from two or more narrower blanks, each with the same waste left on it.",
      formatter,
    ),
    tooWide(
      strips,
      "A strip is wider than most lumber.",
      "Glue it up from narrower boards of the same wood before you mill it.",
      formatter,
    ),
  )
}

private fun tooWide(
  parts: List<CutPart>,
  title: String,
  advice: String,
  formatter: UnitFormatter,
): Issue? {
  val widest = parts.maxOfOrNull { it.ripWidth } ?: return null
  return Issue(
    IssueCode.WIDER_THAN_LUMBER,
    Severity.WARNING,
    title,
    "The cut list asks for ${formatter.formatFine(widest)}, and boards over " +
      "${formatter.format(WIDE_LUMBER)} wide are hard to find. $advice",
    speciesIds = parts.map { it.speciesId }.distinct(),
  )
}
