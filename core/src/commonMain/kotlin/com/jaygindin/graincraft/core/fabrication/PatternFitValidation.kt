package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.kind
import com.jaygindin.graincraft.core.design.modes
import com.jaygindin.graincraft.core.units.Length

internal val LENGTH_RANGE = Length.inches(6)..Length.inches(36)
internal val WIDTH_RANGE = Length.inches(4)..Length.inches(24)
private val THICKNESS_RANGE = Length.inches(0, 3, 4)..Length.inches(3)

/** Serving and cheese boards are often 1/2" to 5/8" thick, and a face-grain board can be. */
private val FACE_GRAIN_THICKNESS_RANGE = Length.inches(0, 1, 2)..Length.inches(3)

/**
 * Bounds on every pattern element. The lower bounds keep the piece count (and the memory a layout
 * needs) small; the upper bound keeps every product in the fitting arithmetic inside a `Long`.
 * Strips and mortar may go down to 1/32", so the auditor's "under 1/8"" warning still applies.
 */
private val MAX_ELEMENT = Length.inches(36)
internal val STRIP_RANGE = Length.inches(0, 1, 32)..MAX_ELEMENT
internal val BLOCK_RANGE = Length.inches(0, 1, 4)..MAX_ELEMENT

/**
 * A basketweave cell is ripped from panel 1 as a stick a cell square, so the cell is capped where
 * the rip stays within a common saw's depth. At the smallest cell and the most strips, a strip is
 * still over 1/8" wide.
 */
internal val BASKETWEAVE_CELL = Length.inches(0, 3, 4)..Length.inches(3)

/** How many strips a basketweave cell may hold; the editor offers only these counts. */
val BASKETWEAVE_STRIPS = 2..5

/**
 * A cube edge from 1/2" to 2", so the parallelogram stock (`a·sin 60°`) is never thicker than 8/4:
 * a laminated bevel blank would put a glue line across every side face.
 */
internal val CUBE_EDGE = Length.inches(0, 1, 2)..Length.inches(2)

/** A bookmatch's seam strip, wide enough to read as a line and narrow enough to stay one. */
internal val SEAM_RANGE = Length.inches(0, 1, 8)..Length.inches(1)

/**
 * A pixel grid's columns and rows are each capped so its cells stay few enough to compile quickly;
 * at the smallest cell the widest board takes 96 columns and the longest 144 rows.
 */
val GRID_SIZE = 1..144

/** How many woods a pixel grid's palette may hold; the editor offers only these. */
val PALETTE_SIZE = 1..8

internal val MIN_PIXEL_CELL = Length.inches(0, 1, 4)

internal fun validate(mode: GrainMode, target: Dimensions, pattern: PatternSpec): CompileError? =
  rangeError("length", target.length, LENGTH_RANGE)
    ?: rangeError("width", target.width, WIDTH_RANGE)
    ?: rangeError(
      "thickness",
      target.thickness,
      if (mode == GrainMode.FACE_GRAIN) FACE_GRAIN_THICKNESS_RANGE else THICKNESS_RANGE,
    )
    ?: patternError(mode, pattern)
    ?: (pattern as? PatternSpec.PixelGrid)?.let { pixelCellError(target, it) }

private fun patternError(mode: GrainMode, pattern: PatternSpec): CompileError? =
  when {
    mode !in pattern.kind.modes -> CompileError.PatternNotAllowedInGrain(mode)
    pattern is PatternSpec.Stripes -> stripesError(mode, pattern)
    pattern is PatternSpec.Checkerboard -> element("targetCell", pattern.targetCell, BLOCK_RANGE)
    pattern is PatternSpec.Brick -> brickError(pattern)
    pattern is PatternSpec.Basketweave -> basketweaveError(pattern)
    pattern is PatternSpec.PixelGrid -> pixelGridError(pattern)
    pattern is PatternSpec.Chaotic -> chaoticError(pattern)
    pattern is PatternSpec.Chevron -> chevronError(pattern)
    pattern is PatternSpec.TumblingCubes -> element("targetEdge", pattern.targetEdge, CUBE_EDGE)
    pattern is PatternSpec.Bookmatch ->
      pattern.seam?.let { element("seamWidth", it.width, SEAM_RANGE) }
    else -> null
  }

/**
 * Why a pixel grid's own fields can't be built, or null: its size and palette out of bounds, or
 * cells that do not fill it or paint with a wood the palette lacks. The editor paints and resizes
 * only a grid that passes, since those index its cells.
 */
fun pixelGridError(pattern: PatternSpec.PixelGrid): CompileError? {
  val expected = pattern.columns * pattern.rows
  val unpainted = pattern.cells.indexOfFirst { it !in pattern.palette.indices }
  return when {
    pattern.columns !in GRID_SIZE -> gridCount("columns", GRID_SIZE)
    pattern.rows !in GRID_SIZE -> gridCount("rows", GRID_SIZE)
    pattern.palette.size !in PALETTE_SIZE -> gridCount("palette", PALETTE_SIZE)
    pattern.cells.size != expected -> CompileError.GridCellCount(expected, pattern.cells.size)
    unpainted >= 0 -> CompileError.PaintOutOfPalette(unpainted)
    else -> null
  }
}

private fun gridCount(field: String, range: IntRange) =
  CompileError.GridCountOutOfRange(field, range.first, range.last)

/**
 * The cell is the board's width over the columns, and the board is as long as its rows of cells
 * whatever the target, so both are checked on the fitted board: the length against the same range
 * as any board's.
 */
private fun pixelCellError(target: Dimensions, pattern: PatternSpec.PixelGrid): CompileError? {
  val cell = target.width / pattern.columns
  return when {
    cell < MIN_PIXEL_CELL -> CompileError.CellTooSmall(MIN_PIXEL_CELL)
    else -> rangeError("gridLength", cell * pattern.rows, LENGTH_RANGE)
  }
}

private fun basketweaveError(pattern: PatternSpec.Basketweave): CompileError? =
  if (pattern.cellStrips.size !in BASKETWEAVE_STRIPS) {
    CompileError.CellStripCount(BASKETWEAVE_STRIPS.first, BASKETWEAVE_STRIPS.last)
  } else {
    element("targetCell", pattern.targetCell, BASKETWEAVE_CELL)
  }

/** Zero or less is reported as such; anything else must lie in `range`. */
internal fun element(field: String, value: Length, range: ClosedRange<Length>): CompileError? =
  if (value > Length.ZERO) rangeError(field, value, range)
  else CompileError.NonPositiveDimension(field)

private fun brickError(pattern: PatternSpec.Brick): CompileError? =
  element("targetBrickWidth", pattern.targetBrickWidth, BLOCK_RANGE)
    ?: element("targetBrickHeight", pattern.targetBrickHeight, BLOCK_RANGE)
    ?: element("mortarWidth", pattern.mortarWidth, STRIP_RANGE)

private fun stripesError(mode: GrainMode, pattern: PatternSpec.Stripes): CompileError? {
  if (pattern.strips.isEmpty()) return CompileError.NoStrips
  val bad = pattern.strips.indexOfFirst { it.width <= Length.ZERO }
  val outside = pattern.strips.indexOfFirst { it.width !in STRIP_RANGE }
  return when {
    bad >= 0 -> CompileError.NonPositiveWidth(bad)
    outside >= 0 -> stripOutOfRange(outside)
    mode == GrainMode.END_GRAIN -> element("rowHeight", pattern.rowHeight, BLOCK_RANGE)
    else -> null
  }
}

internal fun stripOutOfRange(index: Int): CompileError =
  CompileError.StripOutOfRange(index, STRIP_RANGE.start, STRIP_RANGE.endInclusive)

internal fun rangeError(field: String, value: Length, range: ClosedRange<Length>): CompileError? =
  if (value in range) null else CompileError.OutOfRange(field, range.start, range.endInclusive)
