package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.fabrication.GRID_SIZE
import com.jaygindin.graincraft.core.fabrication.LENGTH_RANGE
import com.jaygindin.graincraft.core.fabrication.MIN_PIXEL_CELL
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.abs
import kotlin.math.floor

// How fitMotif and motifFits choose a motif's cell and row count, and where it sits in the grid.

private val HALF_INCH = Length.inches(0, 1, 2)

// Added before flooring so that a half rounds up.
private const val ROUNDING_HALF = 0.5

// Cells of background kept around a single motif, one on each side at the least.
internal const val MARGIN = 2

// A single motif spans at most four fifths of the board each way, leaving a border around it.
private const val FILL_FIFTHS = 4
private const val FIFTHS = 5

// A fill within a twentieth of the best is close enough to prefer its larger, fewer cells.
private const val TWENTIETHS = 20

/** The columns [fitMotif] gives [motif], or null when no cell holds it in the length asked for. */
internal fun fittedAcross(motif: Motif, finished: Dimensions): Int? =
  if (motif.tiled) tiledAcross(motif, finished) else singleAcross(motif, finished)

/** The column counts whose cell is at least the smallest and that leave a margin across. */
internal fun columnCounts(motif: Motif, finished: Dimensions): IntRange {
  val widest = widestCount(finished)
  check(widest >= motif.height + MARGIN) { "no grid fits the motif on $finished" }
  return motif.height + MARGIN..widest
}

/** The most columns across [finished]'s width whose cell is at least the smallest. */
internal fun widestCount(finished: Dimensions): Int =
  (finished.width.nanometres / MIN_PIXEL_CELL.nanometres).toInt()

/** Whether the length asked for, in cells of [across] columns, holds [motif] with margins. */
private fun holdsAlong(motif: Motif, finished: Dimensions, across: Int): Boolean =
  nearestCount(finished.length, finished.width / across) >= motif.width + MARGIN

/**
 * The columns for tiles: the count near half-inch cells, raised while the cell is too big for a
 * tile to fit in the length asked for, or null when even the smallest cell allowed is.
 */
private fun tiledAcross(motif: Motif, finished: Dimensions): Int? {
  val counts = columnCounts(motif, finished)
  val start = maxOf(1, roundToInt(finished.width / HALF_INCH))
  return (start..counts.last).firstOrNull { across ->
    across in counts && holdsAlong(motif, finished, across)
  }
}

/**
 * The columns for a single motif: of the counts whose layout keeps the motif within four fifths of
 * the board each way and whose board is within one cell of the length asked for, the largest cell
 * whose fill (in its tighter direction) is within a twentieth of the best, so the picture fills
 * about four fifths of the board without needlessly small pieces. When none qualifies, the board is
 * too narrow for that border at the smallest cell, so the largest cell that holds the motif with
 * margins is used, unscaled. Null when no cell holds it in the length asked for.
 */
private fun singleAcross(motif: Motif, finished: Dimensions): Int? {
  val counts = columnCounts(motif, finished).filter { holdsAlong(motif, finished, it) }
  val fills = counts.mapNotNull { across ->
    val cell = finished.width / across
    val along = alongCount(motif, finished.length, cell, across) ?: return@mapNotNull null
    val drift = abs((cell * along - finished.length).nanometres)
    if (drift > cell.nanometres) null
    else Layout.of(motif, along, across).fill?.let { across to it }
  }
  val best = fills.maxOfOrNull { it.second }
  return fills.firstOrNull { best != null && it.second.nearly(best) }?.first ?: counts.firstOrNull()
}

/** A fraction compared exactly, so equal fills tie whatever the cell. */
private class Fill(val cells: Int, val of: Int) : Comparable<Fill> {
  override fun compareTo(other: Fill): Int =
    (cells.toLong() * other.of).compareTo(other.cells.toLong() * of)

  /** Whether this is at most a twentieth short of [best]: `cells/of + 1/20 >= best`. */
  fun nearly(best: Fill): Boolean = Fill(TWENTIETHS * cells + of, TWENTIETHS * of) >= best
}

private fun roundToInt(x: Double) = floor(x + ROUNDING_HALF).toInt()

/** The row count nearest [length] that [cell] keeps inside the board's length range. */
private fun nearestCount(length: Length, cell: Length): Int =
  roundToInt(length / cell).coerceIn(countRange(cell))

/** The row counts whose board, [cell] long each, is in the length range. */
private fun countRange(cell: Length): IntRange {
  val unit = cell.nanometres
  val low = (LENGTH_RANGE.start.nanometres + unit - 1) / unit
  val high = LENGTH_RANGE.endInclusive.nanometres / unit
  return low.toInt()..minOf(high, GRID_SIZE.last.toLong()).toInt()
}

/**
 * The row count nearest the length whose layout leaves an even number of cells along it, or null
 * when none in the length range does.
 */
internal fun alongCount(motif: Motif, length: Length, cell: Length, across: Int): Int? =
  countRange(cell)
    .filter { it >= motif.width + MARGIN }
    .sortedWith(
      compareBy<Int> { abs((cell * it - length).nanometres) }.thenBy { it },
    )
    .firstOrNull { Layout.of(motif, it, across).leftoverAlong % 2 == 0 }

/** The (along, across) position of every cell of [motif] in a grid of [along] by [across]. */
internal fun motifCells(motif: Motif, along: Int, across: Int): List<Pair<Int, Int>> =
  Layout.of(motif, along, across).motifCells()

/** Where a motif sits in a grid of [along] rows by [across] columns. */
private class Layout(
  private val motif: Motif,
  private val along: Int,
  private val across: Int,
  private val scale: Int,
  private val tilesAlong: Int,
  private val tilesAcross: Int,
) {
  private val blockAlong =
    if (motif.tiled) tilesAlong * motif.width + tilesAlong - 1 else scale * motif.width
  private val blockAcross =
    if (motif.tiled) tilesAcross * motif.height + tilesAcross - 1 else scale * motif.height

  /**
   * How much of the board a single motif spans in its tighter direction, or null when even unscaled
   * it spans more than four fifths of the board either way.
   */
  val fill: Fill?
    get() =
      if (withinFourFifths(motif, 1, along, across)) {
        maxOf(Fill(blockAlong, along), Fill(blockAcross, across))
      } else {
        null
      }

  /** Cells left along the length once the picture is placed; the offset is half, so it is even. */
  val leftoverAlong: Int
    get() = along - blockAlong

  /** The (along, across) position of every cell of the picture. */
  fun motifCells(): List<Pair<Int, Int>> {
    val startAlong = leftoverAlong / 2
    val startAcross = (across - blockAcross) / 2
    return buildList {
      if (motif.tiled) {
        for (tx in 0 until tilesAlong) {
          for (ty in 0 until tilesAcross) {
            addTile(startAlong + tx * (motif.width + 1), startAcross + ty * (motif.height + 1), 1)
          }
        }
      } else {
        addTile(startAlong, startAcross, scale)
      }
    }
  }

  private fun MutableList<Pair<Int, Int>>.addTile(x0: Int, y0: Int, k: Int) {
    for (y in 0 until motif.height) {
      for (x in 0 until motif.width) {
        if (motif.rows[y][x] != 'X') continue
        for (dx in 0 until k) for (dy in 0 until k) add((x0 + x * k + dx) to (y0 + y * k + dy))
      }
    }
  }

  companion object {
    fun of(motif: Motif, along: Int, across: Int): Layout =
      if (motif.tiled) {
        Layout(
          motif,
          along,
          across,
          scale = 1,
          tilesAlong = (along - 1) / (motif.width + 1),
          tilesAcross = (across - 1) / (motif.height + 1),
        )
      } else {
        Layout(motif, along, across, largestScale(motif, along, across), 0, 0)
      }

    /** The most the motif can be enlarged and still fill at most four fifths each way. */
    private fun largestScale(motif: Motif, along: Int, across: Int): Int =
      generateSequence(1) { it + 1 }
        .takeWhile { withinFourFifths(motif, it, along, across) }
        .lastOrNull() ?: 1

    private fun withinFourFifths(motif: Motif, scale: Int, along: Int, across: Int): Boolean =
      FIFTHS * scale * motif.width <= FILL_FIFTHS * along &&
        FIFTHS * scale * motif.height <= FILL_FIFTHS * across
  }
}
