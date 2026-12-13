package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.fabrication.GRID_SIZE
import com.jaygindin.graincraft.core.fabrication.LENGTH_RANGE
import com.jaygindin.graincraft.core.fabrication.MIN_PIXEL_CELL
import com.jaygindin.graincraft.core.fabrication.WIDTH_RANGE
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.abs
import kotlin.math.floor

/**
 * A hand-drawn picture: `X` is the motif and `.` the background. It is drawn as the paint canvas
 * shows the board, so a row of characters runs along the board's length and the rows run down its
 * width. A [tiled] motif is repeated to fill the board; any other is placed once and enlarged.
 */
class Motif(val rows: List<String>, val tiled: Boolean) {
  init {
    require(rows.isNotEmpty() && rows.first().isNotEmpty()) { "a motif needs at least one cell" }
    require(rows.all { it.length == rows.first().length }) { "motif rows must be equally long" }
    require(rows.all { row -> row.all { it == 'X' || it == '.' } }) { "a motif is X and . only" }
  }

  /** Characters per row: the cells it spans along the board's length. */
  val width: Int
    get() = rows.first().length

  /** Rows: the cells it spans across the board's width. */
  val height: Int
    get() = rows.size
}

/** The ready-made pictures a pixel grid can start from. */
enum class PixelPicture(val title: String, val motif: Motif) {
  HEART(
    "A heart",
    Motif(
      listOf(
        ".XX...XX.",
        "XXXX.XXXX",
        "XXXXXXXXX",
        "XXXXXXXXX",
        ".XXXXXXX.",
        "..XXXXX..",
        "...XXX...",
        "....X....",
      ),
      tiled = false,
    ),
  ),
  HEARTS(
    "Hearts",
    Motif(listOf("XX.XX", "XXXXX", ".XXX.", "..X.."), tiled = true),
  ),
  STAR(
    "A star",
    Motif(
      listOf(
        ".....X.....",
        ".....X.....",
        "....XXX....",
        "XXXXXXXXXXX",
        ".XXXXXXXXX.",
        "..XXXXXXX..",
        "..XXXXXXX..",
        ".XXX...XXX.",
        ".X.......X.",
      ),
      tiled = false,
    ),
  ),
  STARS(
    "Stars",
    Motif(listOf("..X..", ".XXX.", "XXXXX", ".XXX.", ".X.X."), tiled = true),
  ),
  ANCHOR(
    "An anchor",
    Motif(
      listOf(
        "....XXX....",
        "....X.X....",
        "....XXX....",
        ".....X.....",
        "..XXXXXXX..",
        ".....X.....",
        ".....X.....",
        ".....X.....",
        "X....X....X",
        "XX...X...XX",
        ".XX..X..XX.",
        "..XXXXXXX..",
        "....XXX....",
      ),
      tiled = false,
    ),
  ),
}

private val HALF_INCH = Length.inches(0, 1, 2)

// Added before flooring so that a half rounds up.
private const val ROUNDING_HALF = 0.5

// Cells of background kept around a single motif, one on each side at the least.
private const val MARGIN = 2

// A single motif spans at most four fifths of the board each way, leaving a border around it.
private const val FILL_FIFTHS = 4
private const val FIFTHS = 5

// A fill within a twentieth of the best is close enough to prefer its larger, fewer cells.
private const val TWENTIETHS = 20

/**
 * Whether the pictures can be fitted to a board of [finished] size: its length and width are inside
 * the board size range. [fitMotif] requires it; a narrower board has too few cells of the smallest
 * size for a motif, and a wider one more columns than a grid holds.
 */
fun picturesFit(finished: Dimensions): Boolean =
  finished.length in LENGTH_RANGE && finished.width in WIDTH_RANGE

/**
 * The grid for [motif] on a board of [finished] size, with woods [palette]: 0 is the background and
 * 1 the motif. A pixel grid's board is as long as its rows of cells (the cell is the width over the
 * columns). A single motif gets the cell, never under a quarter inch, at which it fills the most of
 * the board up to four fifths in its tighter direction, so a picture is as big as it can be with a
 * border; tiles keep the cell near half an inch, shrunk until a tile fits the length asked for.
 * Either way the row count makes the board closest to that length with an even number of cells left
 * over along it, so the picture is centred and the board reads the same from both ends. The length
 * stays inside the board size range. [finished] must pass [picturesFit].
 */
fun fitMotif(motif: Motif, finished: Dimensions, palette: List<String>): PatternSpec.PixelGrid {
  val across = if (motif.tiled) tiledAcross(motif, finished) else singleAcross(motif, finished)
  val cell = finished.width / across
  val along = alongCount(motif, finished.length, cell, across)
  val cells = MutableList(across * along) { 0 }
  for ((x, y) in Layout.of(motif, along, across).motifCells()) cells[x * across + y] = 1
  return PatternSpec.PixelGrid(
    columns = across,
    rows = along,
    palette = withTwoWoods(palette),
    cells = cells,
  )
}

private fun withTwoWoods(palette: List<String>): List<String> =
  if (palette.size >= 2) palette else palette + FALLBACK_WOODS.first { it !in palette }

/** The column counts whose cell is at least the smallest and that leave a margin across. */
private fun columnCounts(motif: Motif, finished: Dimensions): IntRange {
  val widest = (finished.width.nanometres / MIN_PIXEL_CELL.nanometres).toInt()
  check(widest >= motif.height + MARGIN) { "no grid fits the motif on $finished" }
  return motif.height + MARGIN..widest
}

/** Whether the length asked for, in cells of [across] columns, holds [motif] with margins. */
private fun holdsAlong(motif: Motif, finished: Dimensions, across: Int): Boolean =
  nearestCount(finished.length, finished.width / across) >= motif.width + MARGIN

/**
 * The columns for tiles: the count near half-inch cells, raised while the cell is too big for a
 * tile to fit in the length asked for, and stopping at the smallest cell allowed.
 */
private fun tiledAcross(motif: Motif, finished: Dimensions): Int {
  val counts = columnCounts(motif, finished)
  val start = maxOf(1, roundToInt(finished.width / HALF_INCH))
  return (start..counts.last).firstOrNull { across ->
    across in counts && holdsAlong(motif, finished, across)
  } ?: counts.last
}

/**
 * The columns for a single motif: of the counts whose layout keeps the motif within four fifths of
 * the board each way and whose board is within one cell of the length asked for, the largest cell
 * whose fill (in its tighter direction) is within a twentieth of the best, so the picture fills
 * about four fifths of the board without needlessly small pieces. When none qualifies, the board is
 * too narrow for that border at the smallest cell, so the largest cell that holds the motif with
 * margins is used, unscaled.
 */
private fun singleAcross(motif: Motif, finished: Dimensions): Int {
  val counts = columnCounts(motif, finished).filter { holdsAlong(motif, finished, it) }
  val fills = counts.mapNotNull { across ->
    val cell = finished.width / across
    val along = alongCount(motif, finished.length, cell, across)
    val drift = abs((cell * along - finished.length).nanometres)
    if (drift > cell.nanometres) null
    else Layout.of(motif, along, across).fill?.let { across to it }
  }
  val best = fills.maxOfOrNull { it.second }
  return fills.firstOrNull { best != null && it.second.nearly(best) }?.first
    ?: counts.firstOrNull()
    ?: columnCounts(motif, finished).last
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

/** The row count nearest the length whose layout leaves an even number of cells along it. */
private fun alongCount(motif: Motif, length: Length, cell: Length, across: Int): Int =
  countRange(cell)
    .filter { it >= motif.width + MARGIN }
    .sortedWith(
      compareBy<Int> { abs((cell * it - length).nanometres) }.thenBy { it },
    )
    .firstOrNull { Layout.of(motif, it, across).leftoverAlong % 2 == 0 }
    ?: error("no row count centres the motif")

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
