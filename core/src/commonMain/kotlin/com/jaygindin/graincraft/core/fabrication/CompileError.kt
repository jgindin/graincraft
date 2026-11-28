package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.recipe.RecipeError
import com.jaygindin.graincraft.core.units.Length

/** Why a design cannot be turned into a build plan. */
sealed interface CompileError {
  data class OutOfRange(val field: String, val min: Length, val max: Length) : CompileError

  data object PatternNotAllowedInEdgeGrain : CompileError

  data object NoStrips : CompileError

  data class NonPositiveWidth(val stripIndex: Int) : CompileError

  /** A strip, as drawn or once fitted to the board's width, is outside the buildable range. */
  data class StripOutOfRange(val stripIndex: Int, val min: Length, val max: Length) : CompileError

  /** A basketweave cell holds fewer than `min` or more than `max` strips. */
  data class CellStripCount(val min: Int, val max: Int) : CompileError

  data class NonPositiveDimension(val field: String) : CompileError

  data class UnknownSpecies(val id: String) : CompileError

  data class NoValidSplit(val panel: String, val limit: Length) : CompileError

  /** A cut in `step` needs the blade tilted more than the saw does. */
  data class BladeTiltTooSteep(val step: String, val needed: Double, val max: Double) : CompileError

  /** A cut in `step` is deeper than the saw cuts, at the tilt it is made at. */
  data class CutTooDeep(val step: String, val depth: Length, val max: Length) : CompileError

  /**
   * The pattern's recipe did not run. Builders write only recipes that run, so this is a bug the
   * tests catch, never a fault in the design.
   */
  data class RecipeFailed(val error: RecipeError) : CompileError
}
