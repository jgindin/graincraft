package com.jaygindin.graincraft.core.audit

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Part
import com.jaygindin.graincraft.core.recipe.RecipeEngine
import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter
import kotlin.math.roundToLong

private val MIN_EDGE_STRIP = Length.inches(0, 1, 4)

/**
 * Rows of a chaotic board whose shift leaves less than 1/4" of a strip at a trimmed side. Every
 * strip is at least 1/4" wide, so a part that narrow at a side is what the trim left of one; a part
 * no wider than the engine's tolerance is not there at all.
 */
internal fun edgeSlivers(
  run: RecipeRun,
  finished: Dimensions,
  formatter: UnitFormatter,
): List<Issue> {
  val glues = run.recipe.steps.filterIsInstance<Step.Glue>()
  val slivers =
    if (glues.any { it.rule == ArrangeRule.RANDOM_FLIPS_AND_SHIFTS }) sliverParts(run, finished)
    else emptyList()
  return if (slivers.isEmpty()) emptyList() else listOf(sliverIssue(slivers, formatter))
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
