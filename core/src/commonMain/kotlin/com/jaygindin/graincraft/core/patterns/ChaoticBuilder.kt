package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.SIXTEENTH
import com.jaygindin.graincraft.core.fabrication.shiftSixteenths
import com.jaygindin.graincraft.core.fabrication.validate
import com.jaygindin.graincraft.core.fabrication.widthSixteenths
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter

// The stream names and the order of the draws within each stream are part of the file format.
private const val STRIP_STREAM = "strip"
private const val ROW_STREAM = "row"
private const val TURNED_BELOW = 0.5

/** One strip across panel 1: an index into the pattern's species and its width. */
internal data class ChaosStrip(val species: Int, val width: Length)

/** One row's draw: whether it is turned 180°, and how far it moves across the board. */
internal data class ChaosRow(val flipped: Boolean, val shift: Length)

/**
 * Random-width strips laid left to right across `W1 = W + 2e + 2·maxShift`, so every row, shifted
 * either way, still covers the trimmed width. The panel is centred on the board, as every end-grain
 * panel is; then each row is turned 180° or not and shifted as a whole, as the seed draws.
 */
class ChaoticBuilder(private val pattern: PatternSpec.Chaotic) : PatternBuilder {
  override fun build(
    mode: GrainMode,
    target: Dimensions,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): BuildOutcome {
    validate(mode, target, pattern)?.let {
      return BuildOutcome.Failed(it)
    }
    val w1 = target.width + profile.edgeTrimPerSide * 2 + pattern.maxShift * 2
    val columns =
      chaoticStrips(pattern, w1).map {
        Column(pattern.species[it.species], it.width, StripRole.PLAIN, woodRole = it.species)
      }
    val heights = stripeRowHeights(target.length, pattern.rowHeight)
    val rows =
      chaoticRows(pattern, heights.size).zip(heights) { draw, h ->
        SliceRow(h, rotated = draw.flipped, shift = draw.shift)
      }
    val board = EndGrainBoard(target, columns, rows, null, ArrangeRule.RANDOM_FLIPS_AND_SHIFTS)
    val roles = pattern.species.indices.map { WoodRole("Wood ${it + 1}", RoleKind.MAIN) }
    return writeEndGrain(board, profile).toOutcome(target, emptyList(), roles)
  }
}

/**
 * Strips drawn until they cover `width`, each from stream ("strip", i): first its width in whole
 * sixteenths, then its species, never the previous strip's. The last strip is cut to what remains;
 * when that is under the minimum it joins its left neighbour instead, which may then be wider than
 * the maximum. A strip's draws depend only on its index, so a wider board keeps every strip but the
 * last one or two and adds more.
 */
internal fun chaoticStrips(pattern: PatternSpec.Chaotic, width: Length): List<ChaosStrip> {
  val widths = pattern.widthSixteenths()
  val n = pattern.species.size
  val strips = mutableListOf<ChaosStrip>()
  var covered = Length.ZERO
  while (covered < width) {
    val g = SplitMix64(streamSeed(pattern.seed, STRIP_STREAM, strips.size))
    val w = SIXTEENTH * g.nextInt(widths.first, widths.last)
    val previous = strips.lastOrNull()?.species
    val species =
      if (previous == null) g.nextInt(0, n - 1)
      else g.nextInt(0, n - 2).let { if (it >= previous) it + 1 else it }
    strips += ChaosStrip(species, w)
    covered += w
  }
  val last = strips.removeAt(strips.lastIndex)
  val remainder = last.width - (covered - width)
  if (remainder < pattern.minWidth) {
    val left = strips.removeAt(strips.lastIndex)
    strips += left.copy(width = left.width + remainder)
  } else {
    strips += last.copy(width = remainder)
  }
  return strips
}

/**
 * Each row's draw from stream ("row", j): first the turn, then the shift in whole sixteenths up to
 * the maximum either way. A row's draws depend only on its index, so a longer board keeps them.
 */
internal fun chaoticRows(pattern: PatternSpec.Chaotic, count: Int): List<ChaosRow> {
  val most = pattern.shiftSixteenths()
  return List(count) { j ->
    val g = SplitMix64(streamSeed(pattern.seed, ROW_STREAM, j))
    val flipped = g.nextDouble() < TURNED_BELOW
    ChaosRow(flipped, SIXTEENTH * g.nextInt(-most, most))
  }
}
