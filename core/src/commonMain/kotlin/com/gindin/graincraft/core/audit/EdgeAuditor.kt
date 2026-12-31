package com.gindin.graincraft.core.audit

import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.EdgeProfile
import com.gindin.graincraft.core.design.EdgeTreatments
import com.gindin.graincraft.core.design.JuiceGroove
import com.gindin.graincraft.core.design.fitsOn
import com.gindin.graincraft.core.design.minimumSide
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.units.min

/**
 * Warnings about the edge details on a board of size [finished]. A detail that does not fit is a
 * warning, not an error, so the rest of the build plan still shows while the user fixes it.
 */
fun auditEdges(edges: EdgeTreatments, finished: Dimensions, formatter: UnitFormatter): List<Issue> =
  listOfNotNull(
    edges.juiceGroove?.let { grooveOffTheBoard(it, finished, formatter) },
    edges.juiceGroove?.let { grooveTooDeep(it, finished, formatter) },
    profileTooBig(edges, finished, formatter),
  )

private fun grooveOffTheBoard(
  groove: JuiceGroove,
  finished: Dimensions,
  formatter: UnitFormatter,
): Issue? {
  if (groove.fitsOn(finished.length, finished.width)) return null
  val side = min(finished.length, finished.width)
  return Issue(
    IssueCode.JUICE_GROOVE_DOES_NOT_FIT,
    Severity.WARNING,
    "The juice groove doesn't fit.",
    "${formatter.format(groove.inset)} in and ${formatter.format(groove.width)} wide, it needs " +
      "a board wider than ${formatter.format(groove.minimumSide())}, and this one is " +
      "${formatter.format(side)}. The preview leaves it out; make it narrower or closer to " +
      "the edge.",
  )
}

/** A groove may take up to half the thickness; past that the board is weak along it. */
private fun grooveTooDeep(
  groove: JuiceGroove,
  finished: Dimensions,
  formatter: UnitFormatter,
): Issue? {
  val thickness = finished.thickness
  if (groove.depth * 2 <= thickness) return null
  val through = groove.depth >= thickness
  val depth = formatter.formatFine(groove.depth)
  val board = formatter.formatFine(thickness)
  return Issue(
    IssueCode.JUICE_GROOVE_TOO_DEEP,
    Severity.WARNING,
    if (through) "The juice groove cuts through the board." else "The juice groove is too deep.",
    (if (through) "It is $depth deep and the board is $board thick."
    else
      "At $depth it leaves only ${formatter.formatFine(thickness - groove.depth)} of the board's " +
        "$board under it.") + " Keep it to ${formatter.formatFine(thickness / 2)} or less.",
  )
}

/** The profile is routed along the top and the bottom edges, so the two share the thickness. */
private fun profileTooBig(
  edges: EdgeTreatments,
  finished: Dimensions,
  formatter: UnitFormatter,
): Issue? {
  val name =
    when (edges.edgeProfile) {
      EdgeProfile.NONE -> null
      EdgeProfile.CHAMFER -> "chamfer"
      EdgeProfile.ROUNDOVER -> "roundover"
    }
  if (name == null || edges.edgeProfileSize * 2 <= finished.thickness) return null
  return Issue(
    IssueCode.EDGE_PROFILE_TOO_BIG,
    Severity.WARNING,
    "The $name is too big for the board.",
    "It is routed along both the top and the bottom edges, so on a board " +
      "${formatter.formatFine(finished.thickness)} thick it can be up to " +
      "${formatter.formatFine(finished.thickness / 2)}, and it is " +
      "${formatter.formatFine(edges.edgeProfileSize)}.",
  )
}
