package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.fabrication.LENGTH_RANGE
import com.jaygindin.graincraft.core.fabrication.WIDTH_RANGE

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

/**
 * The ready-made pictures a pixel grid can start from. A picture with a [finer] motif can be drawn
 * in more, smaller cells instead: smoother edges, at the cost of many more pieces to glue up.
 */
enum class PixelPicture(val title: String, val motif: Motif, val finer: Motif? = null) {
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
  STAR_OF_DAVID(
    "A Star of David",
    Motif(
      listOf(
        ".........X.........",
        ".........X.........",
        "........XXX........",
        ".......XXXXX.......",
        ".......XXXXX.......",
        ".XXXXXXXXXXXXXXXXX.",
        ".XXXXXXXXXXXXXXXXX.",
        "..XXXXXXXXXXXXXXX..",
        "..XXXXXXXXXXXXXXX..",
        "...XXXXXXXXXXXXX...",
        "...XXXXXXXXXXXXX...",
        "...XXXXXXXXXXXXX...",
        "..XXXXXXXXXXXXXXX..",
        "..XXXXXXXXXXXXXXX..",
        ".XXXXXXXXXXXXXXXXX.",
        ".XXXXXXXXXXXXXXXXX.",
        ".......XXXXX.......",
        ".......XXXXX.......",
        "........XXX........",
        ".........X.........",
        ".........X.........",
      ),
      tiled = false,
    ),
    finer =
      Motif(
        listOf(
          "............X............",
          "............X............",
          "...........XXX...........",
          "..........XXXXX..........",
          "..........XXXXX..........",
          ".........XXXXXXX.........",
          ".........XXXXXXX.........",
          "XXXXXXXXXXXXXXXXXXXXXXXXX",
          ".XXXXXXXXXXXXXXXXXXXXXXX.",
          ".XXXXXXXXXXXXXXXXXXXXXXX.",
          "..XXXXXXXXXXXXXXXXXXXXX..",
          "..XXXXXXXXXXXXXXXXXXXXX..",
          "...XXXXXXXXXXXXXXXXXXX...",
          "....XXXXXXXXXXXXXXXXX....",
          "....XXXXXXXXXXXXXXXXX....",
          "....XXXXXXXXXXXXXXXXX....",
          "...XXXXXXXXXXXXXXXXXXX...",
          "..XXXXXXXXXXXXXXXXXXXXX..",
          "..XXXXXXXXXXXXXXXXXXXXX..",
          ".XXXXXXXXXXXXXXXXXXXXXXX.",
          ".XXXXXXXXXXXXXXXXXXXXXXX.",
          "XXXXXXXXXXXXXXXXXXXXXXXXX",
          ".........XXXXXXX.........",
          ".........XXXXXXX.........",
          "..........XXXXX..........",
          "..........XXXXX..........",
          "...........XXX...........",
          "............X............",
          "............X............",
        ),
        tiled = false,
      ),
  ),
  DIAMONDS(
    "Diamonds",
    Motif(listOf("..X..", ".XXX.", "XXXXX", ".XXX.", "..X.."), tiled = true),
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
  val across = fittedAcross(motif, finished) ?: columnCounts(motif, finished).last
  val cell = finished.width / across
  val along = alongCount(motif, finished.length, cell, across) ?: error("no row count centres it")
  val cells = MutableList(across * along) { 0 }
  for ((x, y) in motifCells(motif, along, across)) cells[x * across + y] = 1
  return PatternSpec.PixelGrid(
    columns = across,
    rows = along,
    palette = withTwoWoods(palette),
    cells = cells,
  )
}

/**
 * Whether [fitMotif] places [motif] on a board of [finished] size as it is meant to: the board is
 * inside the size range, and some cell of at least a quarter inch holds the motif with its margins
 * both ways in about the length asked for, centred. Otherwise fitMotif falls back to a grid that
 * lengthens the board, or has none, so a motif too big for the board is not offered on it.
 */
fun motifFits(motif: Motif, finished: Dimensions): Boolean {
  val across =
    if (picturesFit(finished) && widestCount(finished) >= motif.height + MARGIN) {
      fittedAcross(motif, finished)
    } else {
      null
    }
  return across != null &&
    alongCount(motif, finished.length, finished.width / across, across) != null
}

/** The pieces to glue up for [grid]: every cell is one. */
fun pieceCount(grid: PatternSpec.PixelGrid): Int = grid.columns * grid.rows

private fun withTwoWoods(palette: List<String>): List<String> =
  if (palette.size >= 2) palette else palette + FALLBACK_WOODS.first { it !in palette }
