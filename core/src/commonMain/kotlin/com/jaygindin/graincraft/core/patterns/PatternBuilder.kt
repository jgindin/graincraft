package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.recipe.Recipe
import com.jaygindin.graincraft.core.recipe.SourceStrip
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter
import kotlin.math.floor

/** A note on how the fit differs from the target, shown to the user as is. */
data class FitNote(val text: String)

/** A wood the pattern asks for; [SourceStrip.woodRole] indexes the builder's list of these. */
data class WoodRole(val label: String, val kind: RoleKind)

enum class RoleKind {
  MAIN,
  ACCENT,
  LIGHTEST,
  MIDDLE,
  DARKEST,
  CONTRAST,
}

/** A pattern built for a target size: its recipe and the size, notes and woods of the fit. */
data class BuildResult(
  val recipe: Recipe,
  val actual: Dimensions,
  val notes: List<FitNote>,
  val roles: List<WoodRole>,
)

sealed interface BuildOutcome {
  data class Ok(val result: BuildResult) : BuildOutcome

  data class Failed(val error: CompileError) : BuildOutcome
}

/** Fits a pattern to the target size and writes the shop recipe that builds it. */
fun interface PatternBuilder {
  fun build(
    mode: GrainMode,
    target: Dimensions,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): BuildOutcome
}

fun builderFor(pattern: PatternSpec): PatternBuilder =
  when (pattern) {
    is PatternSpec.Stripes -> StripesBuilder(pattern)
    is PatternSpec.Checkerboard -> CheckerboardBuilder(pattern)
    is PatternSpec.Brick -> BrickBuilder(pattern)
    is PatternSpec.Basketweave -> BasketweaveBuilder(pattern)
    is PatternSpec.PixelGrid -> PixelGridBuilder(pattern)
    is PatternSpec.Chaotic -> ChaoticBuilder(pattern)
    is PatternSpec.Chevron -> ChevronBuilder(pattern)
    is PatternSpec.TumblingCubes -> TumblingCubesBuilder(pattern)
    is PatternSpec.Bookmatch -> BookmatchBuilder(pattern)
  }

/** How many elements of `element` fit `length`, rounded half up, and at least one. */
internal fun roundedCount(length: Length, element: Length): Int =
  maxOf(1, roundHalfUp(length.nanometres.toDouble() / element.nanometres))

private const val HALF = 0.5

internal fun roundHalfUp(x: Double): Int = floor(x + HALF).toInt()
