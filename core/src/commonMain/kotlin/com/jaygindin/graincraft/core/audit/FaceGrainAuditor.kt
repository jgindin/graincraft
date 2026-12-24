package com.jaygindin.graincraft.core.audit

import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.recipe.Part
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.math.roundToLong

private val MAX_FACE_BOARD = Length.inches(6)

/**
 * The warnings only a face-grain board gets, `face` being the parts that show on it. Every one has
 * the knife-marks note; a board showing more than 6" wide also warns of cupping.
 */
internal fun faceGrainIssues(
  mode: GrainMode,
  face: List<Part>,
  woods: Woods,
  formatter: UnitFormatter,
): List<Issue> =
  if (mode == GrainMode.FACE_GRAIN) wideBoards(face, woods, formatter) + knifeMarks()
  else emptyList()

/**
 * One warning for each wood and width over the limit, measured as the board shows it, after the
 * trim. A resawn part is left out: it is half of a bookmatch, and ripping it would undo the match.
 * Widths are written to the 64th, so one just over the limit does not read as the limit itself.
 */
private fun wideBoards(face: List<Part>, woods: Woods, formatter: UnitFormatter): List<Issue> =
  face
    .filter { it.sawnAt == null }
    .map { part -> part to part.shape.bounds().let { Length((it.x1 - it.x0).roundToLong()) } }
    .filter { (_, width) -> width > MAX_FACE_BOARD }
    .groupBy { (part, width) -> part.strip.speciesId to width }
    .mapNotNull { (board, parts) ->
      val (speciesId, width) = board
      val wood = woods.byId(speciesId) ?: return@mapNotNull null
      Issue(
        IssueCode.FACE_GRAIN_WIDE_BOARD,
        Severity.WARNING,
        "Wide face-grain boards cup.",
        "${wood.name} at ${formatter.formatFine(width)} is over " +
          "${formatter.formatFine(MAX_FACE_BOARD)}; rip it and glue it back with the rings " +
          "alternating, or use narrower boards.",
        listOf(speciesId),
        parts.map { it.first.strip.id }.distinct().sorted(),
      )
    }

private fun knifeMarks(): List<Issue> =
  listOf(
    Issue(
      IssueCode.FACE_GRAIN_KNIFE_MARKS,
      Severity.INFO,
      "Face grain shows knife marks sooner than edge or end grain.",
      "It suits serving and light cutting best.",
    ),
  )
