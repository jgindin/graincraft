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

private const val BRICK_ROLE = 0
private const val MORTAR_ROLE = 1

private val ROLES = listOf(WoodRole("Bricks", RoleKind.MAIN), WoodRole("Mortar", RoleKind.CONTRAST))

/**
 * Rows of bricks with mortar strips between them and mortar rows between the rows. Brick heights
 * fill the length; the brick width is kept as given and the width is filled by trimming. Every
 * other brick row is shifted half a brick and mortar across; mortar rows are neither shifted nor
 * turned.
 */
class BrickBuilder(private val pattern: PatternSpec.Brick) : PatternBuilder {
  override fun build(
    mode: GrainMode,
    target: Dimensions,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): BuildOutcome {
    validate(mode, target, pattern)?.let {
      return BuildOutcome.Failed(it)
    }
    val m = pattern.mortarWidth
    val halfPeriod = (pattern.targetBrickWidth + m) / 2
    val rows =
      brickRowHeights(target, pattern).flatMapIndexed { k, h ->
        val shift = if (k % 2 == 1) halfPeriod else Length.ZERO
        listOfNotNull(SliceRow(m, mortar = true).takeIf { k > 0 }, SliceRow(h, shift = shift))
      }
    val mortar = Mortar(pattern.mortarSpecies, m, MORTAR_ROLE)
    val columns = brickSequence(target.width, profile.edgeTrimPerSide)
    val board =
      EndGrainBoard(target, columns, rows, mortar, ArrangeRule.ALTERNATE_SHIFTED_WITH_MORTAR)
    return writeEndGrain(board, profile).toOutcome(target, emptyList(), ROLES)
  }

  /**
   * `n` bricks and `n - 1` mortar strips, with `n` chosen so a row shifted by half a period still
   * covers the trimmed width. The excess is trimmed from both sides, so no strip gets extra width.
   */
  private fun brickSequence(width: Length, e: Length): List<Column> {
    val b = pattern.targetBrickWidth
    val m = pattern.mortarWidth
    val p = b + m
    val needed = width + e * 2 + p + m
    val n = ((needed.nanometres + p.nanometres - 1) / p.nanometres).toInt()
    return List(2 * n - 1) { i ->
      if (i % 2 == 0) Column(pattern.brickSpecies, b, StripRole.BRICK, BRICK_ROLE)
      else Column(pattern.mortarSpecies, m, StripRole.MORTAR, MORTAR_ROLE)
    }
  }
}

/** Brick row heights that, with a mortar row between each pair, sum to the length exactly. */
internal fun brickRowHeights(target: Dimensions, pattern: PatternSpec.Brick): List<Length> {
  val m = pattern.mortarWidth
  val period = (target.length + m).nanometres.toDouble()
  val nb = maxOf(1, roundHalfUp(period / (pattern.targetBrickHeight + m).nanometres))
  return splitEvenly(target.length - m * (nb - 1), nb)
}
