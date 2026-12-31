package com.gindin.graincraft.core.audit

import com.gindin.graincraft.core.design.FlatteningMethod
import com.gindin.graincraft.core.geometry.Vec2
import com.gindin.graincraft.core.recipe.RecipeEngine
import com.gindin.graincraft.core.recipe.RecipeRun
import com.gindin.graincraft.core.recipe.Step
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter
import kotlin.math.hypot
import kotlin.math.roundToLong

/**
 * One warning for each end-grain glue-up in [run] that a drum sander has to flatten and can't take.
 * The sander's width is the user's to set, so nothing is said while it isn't.
 */
internal fun auditSander(
  run: RecipeRun,
  profile: ShopProfile,
  formatter: UnitFormatter,
): List<Issue> {
  val limit = profile.drumSanderMaxWidth ?: return emptyList()
  return run.recipe.steps
    .filterIsInstance<Step.FlattenEndGrain>()
    .filter { it.method == FlatteningMethod.DRUM_SANDER }
    .mapNotNull { step ->
      val width = narrowestWidth(run, step.assembly)
      if (width <= limit.nanometres + RecipeEngine.TOLERANCE_NM) return@mapNotNull null
      val what = if (step.assembly == run.recipe.board) "board" else "panel"
      Issue(
        IssueCode.TOO_WIDE_FOR_DRUM_SANDER,
        Severity.WARNING,
        "The glued $what is too wide for your drum sander.",
        "It is ${formatter.formatFine(Length(width.roundToLong()))} across at its narrowest when " +
          "it is flattened, and your sander takes ${formatter.formatFine(limit)}. Choose another " +
          "end-grain flattening method in Shop, or make the board smaller.",
      )
    }
}

/**
 * How wide the glue-up [name] is, in nanometres, as it comes out of the clamps: across its length,
 * its width, or the lines it is ripped along next, whichever is least. A staircase of rows lies
 * diagonally in its bounding box, so only the last is its real width.
 */
private fun narrowestWidth(run: RecipeRun, name: String): Double {
  val glue = run.recipe.steps.filterIsInstance<Step.Glue>().single { it.into == name }
  val corners =
    glue.placements.flatMap { p ->
      run.assemblies.getValue(p.assembly).parts.flatMap { it.shape.transformed(p.transform).points }
    }
  val rips =
    run.recipe.steps
      .filterIsInstance<Step.RipAssembly>()
      .filter { it.from == name }
      .map { it.lines.first().direction }
      .map { d -> hypot(d.x, d.y).let { Vec2(-d.y / it, d.x / it) } }
  return (listOf(Vec2(1.0, 0.0), Vec2(0.0, 1.0)) + rips).minOf { across ->
    val at = corners.map { it.x * across.x + it.y * across.y }
    at.max() - at.min()
  }
}
