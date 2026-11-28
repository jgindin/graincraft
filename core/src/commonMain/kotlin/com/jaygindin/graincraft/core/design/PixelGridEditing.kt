package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.fabrication.GRID_SIZE
import com.jaygindin.graincraft.core.patterns.panelPlan

private fun PatternSpec.PixelGrid.contains(cell: Cell) =
  cell.column in 0 until columns && cell.row in 0 until rows

private fun PatternSpec.PixelGrid.at(cell: Cell) = cells[cell.row * columns + cell.column]

/**
 * The grid with each of [cells] painted palette entry [index]; a cell outside the grid is ignored,
 * and an index outside the palette changes nothing.
 */
fun PatternSpec.PixelGrid.paint(cells: Collection<Cell>, index: Int): PatternSpec.PixelGrid {
  if (index !in palette.indices) return this
  val next = this.cells.toMutableList()
  for (cell in cells) if (contains(cell)) next[cell.row * columns + cell.column] = index
  return copy(cells = next)
}

/**
 * The grid with the 4-connected region of cells that share [at]'s entry painted [index], so the
 * fill stops at any other species, and at a diagonal.
 */
fun PatternSpec.PixelGrid.flood(at: Cell, index: Int): PatternSpec.PixelGrid =
  if (!contains(at) || index !in palette.indices || at(at) == index) this
  else copy(cells = floodedCells(at, index))

private fun PatternSpec.PixelGrid.floodedCells(at: Cell, index: Int): List<Int> {
  val from = at(at)
  val next = cells.toMutableList()
  val pending = ArrayDeque(listOf(at))
  next[at.row * columns + at.column] = index
  while (pending.isNotEmpty()) {
    for (n in neighbours(pending.removeLast())) {
      if (contains(n) && next[n.row * columns + n.column] == from) {
        next[n.row * columns + n.column] = index
        pending += n
      }
    }
  }
  return next
}

private fun neighbours(c: Cell) =
  listOf(
    Cell(c.column - 1, c.row),
    Cell(c.column + 1, c.row),
    Cell(c.column, c.row - 1),
    Cell(c.column, c.row + 1),
  )

/**
 * [cell] and its reflections across the grid's vertical axis (left-right) and horizontal axis
 * (top-bottom), as the mirror toggles ask; the set is one cell when neither is on or the cell is on
 * the axis.
 */
fun mirrorCells(
  cell: Cell,
  columns: Int,
  rows: Int,
  leftRight: Boolean,
  topBottom: Boolean,
): Set<Cell> {
  val result = mutableSetOf(cell)
  if (leftRight) result += result.map { it.copy(column = columns - 1 - it.column) }
  if (topBottom) result += result.map { it.copy(row = rows - 1 - it.row) }
  return result
}

/**
 * The grid at `columns` × `rows`, clamped to the allowed sizes, keeping the top-left cells and
 * filling new ones with the first palette entry.
 */
fun PatternSpec.PixelGrid.resized(columns: Int, rows: Int): PatternSpec.PixelGrid {
  val c = columns.coerceIn(GRID_SIZE)
  val r = rows.coerceIn(GRID_SIZE)
  val next =
    List(c * r) { i ->
      val column = i % c
      val row = i / c
      if (column < this.columns && row < this.rows) cells[row * this.columns + column] else 0
    }
  return copy(columns = c, rows = r, cells = next)
}

/** How many painted cells (any but the first palette entry) [resized] to this size would drop. */
fun PatternSpec.PixelGrid.paintedCellsLostBy(columns: Int, rows: Int): Int {
  val c = columns.coerceIn(GRID_SIZE)
  val r = rows.coerceIn(GRID_SIZE)
  return cells.indices.count { i ->
    cells[i] != 0 && (i % this.columns >= c || i / this.columns >= r)
  }
}

/**
 * The grid without palette entry [index]: its cells take [replacement] and the higher entries move
 * down one place, so every cell keeps its wood. The last entry cannot be removed, and a replacement
 * that is the removed entry or not in the palette changes nothing.
 */
fun PatternSpec.PixelGrid.withoutPaletteEntry(
  index: Int,
  replacement: Int,
): PatternSpec.PixelGrid {
  val refused =
    palette.size <= 1 ||
      index !in palette.indices ||
      replacement == index ||
      replacement !in palette.indices
  if (refused) return this
  fun shifted(i: Int) = if (i > index) i - 1 else i
  return copy(
    palette = palette.filterIndexed { i, _ -> i != index },
    cells = cells.map { shifted(if (it == index) replacement else it) },
  )
}

/** How many different panels the rows need: the live count the painting status line shows. */
fun PatternSpec.PixelGrid.panelCount(): Int = panelPlan().panels.size
