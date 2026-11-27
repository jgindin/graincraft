package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.patterns.brickRowHeights
import com.jaygindin.graincraft.core.patterns.checkerFit
import com.jaygindin.graincraft.core.patterns.stripeRowHeights
import com.jaygindin.graincraft.core.patterns.stripeWidths
import com.jaygindin.graincraft.core.patterns.tooNarrow
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter

/** One strip across the width; `finishedWidth` is the visible width, before any trim allowance. */
data class FitStrip(val speciesId: String, val finishedWidth: Length, val role: StripRole)

enum class RowKind {
  PLAIN,
  BRICK,
  MORTAR,
}

/** One row along the length. */
data class FitRow(val kind: RowKind, val height: Length)

/** `rotateAlternateRows` is set for a checkerboard, whose odd rows are turned 180° about Z. */
data class Fit(
  val columns: List<FitStrip>,
  val rows: List<FitRow>,
  val actual: Dimensions,
  val notes: List<String>,
  val rotateAlternateRows: Boolean = false,
)

sealed interface FitResult {
  data class Ok(val fit: Fit) : FitResult

  data class Failed(val error: CompileError) : FitResult
}

/**
 * Adjusts the pattern's elements to the target size and reports the size actually reached. The
 * fitting itself is the pattern builders'; this keeps the phase 1 shape for its readers.
 */
fun fitPattern(
  mode: GrainMode,
  target: Dimensions,
  pattern: PatternSpec,
  formatter: UnitFormatter,
): FitResult {
  validate(mode, target, pattern)?.let {
    return FitResult.Failed(it)
  }
  return when (pattern) {
    is PatternSpec.Stripes -> fitStripes(mode, target, pattern)
    is PatternSpec.Checkerboard -> FitResult.Ok(fitCheckerboard(target, pattern, formatter))
    is PatternSpec.Brick -> FitResult.Ok(fitBrick(target, pattern))
  }
}

private fun fitStripes(
  mode: GrainMode,
  target: Dimensions,
  pattern: PatternSpec.Stripes,
): FitResult {
  val widths = stripeWidths(pattern.strips.map { it.width }, target.width)
  tooNarrow(widths)?.let {
    return FitResult.Failed(it)
  }
  val columns =
    pattern.strips.mapIndexed { i, s -> FitStrip(s.speciesId, widths[i], StripRole.PLAIN) }
  val rows =
    if (mode == GrainMode.EDGE_GRAIN) {
      listOf(FitRow(RowKind.PLAIN, target.length))
    } else {
      stripeRowHeights(target.length, pattern.rowHeight).map { FitRow(RowKind.PLAIN, it) }
    }
  return FitResult.Ok(Fit(columns, rows, target, emptyList()))
}

private fun fitCheckerboard(
  target: Dimensions,
  pattern: PatternSpec.Checkerboard,
  formatter: UnitFormatter,
): Fit {
  val fit = checkerFit(target, pattern, formatter)
  val columns =
    fit.columns.mapIndexed { i, w ->
      FitStrip(if (i % 2 == 0) pattern.speciesA else pattern.speciesB, w, StripRole.PLAIN)
    }
  val rows = fit.rows.map { FitRow(RowKind.PLAIN, it) }
  val actual = target.copy(length = fit.length)
  return Fit(columns, rows, actual, fit.notes, rotateAlternateRows = true)
}

private fun fitBrick(target: Dimensions, pattern: PatternSpec.Brick): Fit {
  val m = pattern.mortarWidth
  val heights = brickRowHeights(target, pattern)
  val columns =
    listOf(
      FitStrip(pattern.brickSpecies, pattern.targetBrickWidth, StripRole.BRICK),
      FitStrip(pattern.mortarSpecies, m, StripRole.MORTAR),
    )
  val rows =
    List(2 * heights.size - 1) { i ->
      if (i % 2 == 0) FitRow(RowKind.BRICK, heights[i / 2]) else FitRow(RowKind.MORTAR, m)
    }
  // Brick width is the target as given; the width is filled by trimming later.
  return Fit(columns, rows, target, emptyList())
}
