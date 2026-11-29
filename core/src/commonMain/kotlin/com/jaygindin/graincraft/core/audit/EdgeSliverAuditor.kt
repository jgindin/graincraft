package com.jaygindin.graincraft.core.audit

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Part
import com.jaygindin.graincraft.core.recipe.RecipeEngine
import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter
import kotlin.math.roundToLong

private val MIN_EDGE_STRIP = Length.inches(0, 1, 4)

/**
 * Board glue-ups that shift their rows against the sides, so the side trim can cut a piece to any
 * width. Stripes, checkerboards and painted grids line up with the sides, and their trim leaves the
 * outer strips as designed.
 */
private val SHIFTING_RULES =
  setOf(
    ArrangeRule.ALTERNATE_SHIFTED_WITH_MORTAR,
    ArrangeRule.ROWS_SHIFTED_BY_CELL,
    ArrangeRule.RANDOM_FLIPS_AND_SHIFTS,
    ArrangeRule.BANDS_SHIFTED_HALF,
  )

/**
 * The [parts] of a shifted end-grain board that the side trim cut: each lies along a side that its
 * strip, placed whole, would reach past. A part turned at an angle is measured by its strip, so the
 * trim never makes it thin.
 */
internal fun trimmedSideParts(run: RecipeRun, finished: Dimensions, parts: List<Part>): List<Part> {
  val shifted = run.recipe.steps.filterIsInstance<Step.Glue>().any { it.rule in SHIFTING_RULES }
  if (run.recipe.view != View.END_GRAIN_FACE || !shifted) return emptyList()
  val t = RecipeEngine.TOLERANCE_NM
  val l = finished.length.nanometres
  val w = finished.width.nanometres
  return parts.filter { part ->
    val b = part.shape.bounds()
    val whole = part.strip.profile.transformed(part.fromStrip).bounds()
    part.fromStrip.axisAligned &&
      ((b.x0 <= t && whole.x0 < -t) ||
        (b.y0 <= t && whole.y0 < -t) ||
        (b.x1 >= l - t && whole.x1 > l + t) ||
        (b.y1 >= w - t && whole.y1 > w + t))
  }
}

/**
 * Edge slivers, each reported once. A chaotic board names its rows whose shift leaves less than
 * 1/4" of a strip at a trimmed side: every strip is at least 1/4" wide, so a part that narrow at a
 * side is what the trim left of one. Any other piece the trim cuts under 1/8" across, out of
 * [trimmed], is reported as the trim's. A part no wider than the engine's tolerance is not there.
 */
internal fun edgeSlivers(
  run: RecipeRun,
  finished: Dimensions,
  trimmed: List<Part>,
  formatter: UnitFormatter,
): List<Issue> {
  val glues = run.recipe.steps.filterIsInstance<Step.Glue>()
  val rows =
    if (glues.any { it.rule == ArrangeRule.RANDOM_FLIPS_AND_SHIFTS }) sliverParts(run, finished)
    else emptyList()
  val others = trimmed.filter { part ->
    val across = part.shape.minWidth()
    part !in rows && across > RecipeEngine.TOLERANCE_NM && across < MIN_STRIP.nanometres
  }
  return listOfNotNull(
    rows.takeIf { it.isNotEmpty() }?.let { sliverIssue(it, formatter) },
    others.takeIf { it.isNotEmpty() }?.let { trimIssue(it, formatter) },
  )
}

private fun sliverParts(run: RecipeRun, finished: Dimensions): List<Part> {
  val tolerance = RecipeEngine.TOLERANCE_NM
  val width = finished.width.nanometres
  return run.assemblies.getValue(run.recipe.board).parts.filter { part ->
    val b = part.shape.bounds()
    val across = b.y1 - b.y0
    (b.y0 <= tolerance || b.y1 >= width - tolerance) &&
      across > tolerance &&
      across < MIN_EDGE_STRIP.nanometres
  }
}

private fun sliverIssue(slivers: List<Part>, formatter: UnitFormatter): Issue {
  val rows = slivers.mapNotNull { it.sliceIndex }.distinct().sorted().map { "${it + 1}" }
  val which =
    if (rows.size == 1) "row ${rows.single()}"
    else "rows ${rows.dropLast(1).joinToString(", ")} and ${rows.last()}"
  val narrowest = Length(slivers.minOf { it.shape.bounds().let { b -> b.y1 - b.y0 } }.roundToLong())
  return Issue(
    IssueCode.EDGE_SLIVER,
    Severity.INFO,
    "A row's shift leaves a thin strip at the board's side.",
    "In $which, less than ${formatter.format(MIN_EDGE_STRIP)} of a strip is left at a trimmed " +
      "side (the narrowest is ${formatter.format(narrowest)}). A sliver that thin can chip out " +
      "or come loose; a new seed or a smaller maximum shift moves it.",
    slivers.map { it.strip.speciesId }.distinct(),
    slivers.map { it.strip.id }.distinct().sorted(),
  )
}

private fun trimIssue(slivers: List<Part>, formatter: UnitFormatter): Issue {
  val narrowest = Length(slivers.minOf { it.shape.minWidth() }.roundToLong())
  return Issue(
    IssueCode.EDGE_SLIVER,
    Severity.INFO,
    "The trim leaves thin pieces at the board's sides.",
    "At a trimmed side, the pattern leaves pieces less than ${formatter.format(MIN_STRIP)} " +
      "across (the narrowest is ${formatter.formatPrecise(narrowest)}). A sliver that thin can " +
      "chip out or come loose; a slightly different board size or pattern size moves it.",
    slivers.map { it.strip.speciesId }.distinct(),
    slivers.map { it.strip.id }.distinct().sorted(),
  )
}
