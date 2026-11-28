package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.validate
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter

private val ROLES =
  listOf(WoodRole("Wood A", RoleKind.CONTRAST), WoodRole("Wood B", RoleKind.CONTRAST))

/**
 * An even number of square cells across the width, A first. The length is a whole number of cells,
 * so it can differ from the target; every other row is turned 180°, which swaps the colours.
 */
class CheckerboardBuilder(private val pattern: PatternSpec.Checkerboard) : PatternBuilder {
  override fun build(
    mode: GrainMode,
    target: Dimensions,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): BuildOutcome {
    validate(mode, target, pattern)?.let {
      return BuildOutcome.Failed(it)
    }
    val fit = checkerFit(target, pattern, formatter)
    val actual = target.copy(length = fit.length)
    val columns =
      withSideTrim(fit.columns, profile.edgeTrimPerSide).mapIndexed { i, w ->
        val species = if (i % 2 == 0) pattern.speciesA else pattern.speciesB
        Column(species, w, StripRole.PLAIN, woodRole = i % 2)
      }
    val rows = fit.rows.mapIndexed { i, h -> SliceRow(h, rotated = i % 2 == 1) }
    val board = EndGrainBoard(actual, columns, rows, null, ArrangeRule.ALTERNATE_ROTATED)
    return writeEndGrain(board, profile).toOutcome(actual, fit.notes.map(::FitNote), ROLES)
  }
}

/** Finished column widths, row heights, the length they reach, and a note when it is off. */
internal class CheckerFit(
  val columns: List<Length>,
  val rows: List<Length>,
  val length: Length,
  val notes: List<String>,
)

internal fun checkerFit(
  target: Dimensions,
  pattern: PatternSpec.Checkerboard,
  formatter: UnitFormatter,
): CheckerFit {
  val cell = pattern.targetCell.nanometres
  val m = maxOf(2, 2 * roundHalfUp(target.width.nanometres.toDouble() / (2.0 * cell)))
  val s = target.width / m
  val n = roundedCount(target.length, s)
  val length = s * n
  // Column widths sum to the width exactly; they differ from `s` by at most a nanometre.
  return CheckerFit(
    splitEvenly(target.width, m),
    List(n) { s },
    length,
    listOfNotNull(squareLengthNote(length, target.length, formatter)),
  )
}

/** Why a board of square cells is `length` long rather than `target`, if it is not. */
internal fun squareLengthNote(length: Length, target: Length, formatter: UnitFormatter): String? {
  // Nanometre drift from rounding the cell is not a difference worth reporting.
  if (length.roundToSixtyFourth() == target) return null
  val diff = if (length > target) length - target else target - length
  val direction = if (length > target) "over" else "under"
  return "Length is ${formatter.format(length)} (target ${formatter.format(target)}), " +
    "${formatter.format(diff)} $direction target, to keep squares square"
}
