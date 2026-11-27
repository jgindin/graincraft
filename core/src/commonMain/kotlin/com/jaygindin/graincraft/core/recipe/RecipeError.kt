package com.jaygindin.graincraft.core.recipe

import com.jaygindin.graincraft.core.units.Length

/**
 * Why a recipe could not run. Recipes are built by code, so each of these is a bug caught by tests,
 * never shown to the user. `step` is the index into `Recipe.steps`; the final board check reports
 * `steps.size`.
 */
sealed interface RecipeError {
  data class Overlap(val step: Int, val area: Double) : RecipeError

  data class Gap(val area: Double) : RecipeError

  data class TooManyParts(val count: Int) : RecipeError

  data class TooShort(val step: Int, val needed: Length, val has: Length) : RecipeError

  data class UnknownAssembly(val step: Int, val name: String) : RecipeError

  /** Assemblies glued side by side must be the same length along the fibres. */
  data class LengthMismatch(val step: Int, val expected: Length, val actual: Length) : RecipeError

  /** A step that contradicts itself, such as a name count that does not match its pieces. */
  data class InvalidStep(val step: Int, val reason: String) : RecipeError
}
