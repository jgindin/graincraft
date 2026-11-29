package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.recipe.MilledPart
import com.jaygindin.graincraft.core.recipe.Recipe
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToLong

private const val HALF_TURN_DEGREES = 180.0

/** How deep the saw cuts with the blade tilted `degrees` from square. */
internal fun ShopProfile.depthAtTilt(degrees: Double): Length =
  Length((maxCutDepth.nanometres * cos(degrees * PI / HALF_TURN_DEGREES)).roundToLong())

/**
 * The first cut in `recipe` the shop's saw can't make: a tilt past the blade's, or a cut deeper
 * than the saw reaches at that tilt. Crosscuts and rips are made square.
 */
internal fun shopLimitError(recipe: Recipe, profile: ShopProfile): CompileError? =
  recipe.steps.firstNotNullOfOrNull { step ->
    when (step) {
      is Step.Crosscut ->
        tooDeep("crosscutting panel ${step.from} into slices", step.depth, 0.0, profile)
      is Step.RipAssembly ->
        tooDeep("ripping panel ${step.from} into pieces", step.depth, 0.0, profile)
      is Step.Mill -> step.parts.firstNotNullOfOrNull { bevelError(it, profile) }
      else -> null
    }
  }

private fun bevelError(part: MilledPart, profile: ShopProfile): CompileError? {
  val bevel = part.bevel ?: return null
  val step = "bevel-ripping the ${part.speciesId} blanks"
  // The blade passes through the stock's thickness, which is its width when it stands on edge,
  // unless the bevel stops part way up.
  val depth = bevel.depth ?: if (bevel.stockOnEdge) part.width else part.height
  return if (bevel.tiltDegrees > profile.maxBladeTiltDegrees) {
    CompileError.BladeTiltTooSteep(step, bevel.tiltDegrees, profile.maxBladeTiltDegrees)
  } else {
    tooDeep(step, depth, bevel.tiltDegrees, profile)
  }
}

private fun tooDeep(
  step: String,
  depth: Length,
  tilt: Double,
  profile: ShopProfile,
): CompileError? {
  val max = profile.depthAtTilt(tilt)
  return if (depth > max) CompileError.CutTooDeep(step, depth, max) else null
}
