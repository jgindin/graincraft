package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.Examples
import kotlin.test.Test
import kotlin.test.assertEquals

/** The pixel grid's pure editing operations. */
class PixelGridEditingTest {
  private val ids = listOf("a", "b", "c")

  /** A grid from rows of digits, "012" being palette indices. */
  private fun grid(vararg rows: String, palette: List<String> = ids) =
    PatternSpec.PixelGrid(
      rows[0].length,
      rows.size,
      palette,
      rows.flatMap { r -> r.map { it - '0' } },
    )

  private fun PatternSpec.PixelGrid.text() = cells.chunked(columns).map { it.joinToString("") }

  @Test
  fun paintSetsCellsAndIgnoresOutOfRangeOnes() {
    val g =
      grid("000", "000")
        .paint(listOf(Cell(0, 0), Cell(2, 1), Cell(3, 0), Cell(0, 2), Cell(-1, 0)), 1)
    assertEquals(listOf("100", "001"), g.text())
  }

  @Test
  fun paintWithAnIndexOutsideThePaletteChangesNothing() {
    val g = grid("00")
    assertEquals(g, g.paint(listOf(Cell(0, 0)), 3))
    assertEquals(g, g.paint(listOf(Cell(0, 0)), -1))
  }

  @Test
  fun floodFillsTheFourConnectedRegionOnly() {
    val g = grid("0010", "0110", "1000")
    // The region of the 0 at (0,0) is the left two cells of the top rows; the diagonal 0 at (1,2)
    // is not joined to it, and the region does not cross the 1s.
    assertEquals(listOf("2210", "2110", "1000"), g.flood(Cell(0, 0), 2).text())
  }

  @Test
  fun floodDoesNotCrossOtherSpecies() {
    val g = grid("0102", "0102")
    assertEquals(listOf("1102", "1102"), g.flood(Cell(0, 1), 1).text())
  }

  @Test
  fun floodWithTheSameIndexOrOutsideTheGridChangesNothing() {
    val g = grid("01", "10")
    assertEquals(g, g.flood(Cell(0, 0), 0))
    assertEquals(g, g.flood(Cell(5, 5), 2))
  }

  @Test
  fun mirrorCombinations() {
    val c = Cell(1, 0)
    assertEquals(setOf(c), mirrorCells(c, 5, 4, leftRight = false, topBottom = false))
    assertEquals(setOf(c, Cell(3, 0)), mirrorCells(c, 5, 4, leftRight = true, topBottom = false))
    assertEquals(setOf(c, Cell(1, 3)), mirrorCells(c, 5, 4, leftRight = false, topBottom = true))
    assertEquals(
      setOf(c, Cell(3, 0), Cell(1, 3), Cell(3, 3)),
      mirrorCells(c, 5, 4, leftRight = true, topBottom = true),
    )
  }

  @Test
  fun mirrorOfACentreCellIsItself() {
    val c = Cell(2, 1)
    assertEquals(setOf(c), mirrorCells(c, 5, 3, leftRight = true, topBottom = true))
  }

  @Test
  fun resizeKeepsTheTopLeftAndFillsNewCellsWithZero() {
    val g = grid("12", "21")
    assertEquals(listOf("120", "210", "000"), g.resized(3, 3).text())
    assertEquals(listOf("1"), g.resized(1, 1).text())
    assertEquals(listOf("12", "21"), g.resized(2, 2).text())
  }

  @Test
  fun resizeStaysWithinTheBounds() {
    val g = grid("12", "21")
    assertEquals(144, g.resized(500, 3).columns)
    assertEquals(1, g.resized(0, -4).rows)
    assertEquals(1, g.resized(0, -4).columns)
    assertEquals(144 * 3, g.resized(500, 3).cells.size)
  }

  @Test
  fun paintedCellsLostCountsNonZeroCellsOutsideTheNewSize() {
    val g = grid("120", "201", "011")
    assertEquals(0, g.paintedCellsLostBy(3, 3))
    assertEquals(0, g.paintedCellsLostBy(5, 5))
    // Dropping the right column loses 0, 1, 1 -> two painted; dropping the bottom row loses 0 1 1.
    assertEquals(2, g.paintedCellsLostBy(2, 3))
    assertEquals(2, g.paintedCellsLostBy(3, 2))
    // Six cells are painted and the top-left one stays, so keeping only it loses five.
    assertEquals(5, g.paintedCellsLostBy(1, 1))
  }

  @Test
  fun removingAnEntryRepaintsItsCellsAndShiftsTheHigherOnes() {
    val g = grid("0123", "3210", palette = listOf("a", "b", "c", "d"))
    // Remove b (1), replaced by c (2): b's cells become c, c and d shift down to 1 and 2.
    val r = g.withoutPaletteEntry(1, 2)
    assertEquals(listOf("a", "c", "d"), r.palette)
    assertEquals(listOf("0112", "2110"), r.text())
  }

  @Test
  fun removingAnEntryReplacedByALowerOne() {
    val g = grid("0123", palette = listOf("a", "b", "c", "d"))
    val r = g.withoutPaletteEntry(2, 0)
    assertEquals(listOf("a", "b", "d"), r.palette)
    assertEquals(listOf("0102"), r.text())
  }

  @Test
  fun removingTheLastEntryOrWithABadReplacementChangesNothing() {
    val one = grid("00", palette = listOf("a"))
    assertEquals(one, one.withoutPaletteEntry(0, 0))
    val g = grid("012")
    assertEquals(g, g.withoutPaletteEntry(1, 1))
    assertEquals(g, g.withoutPaletteEntry(1, 9))
    assertEquals(g, g.withoutPaletteEntry(7, 0))
  }

  @Test
  fun panelCountCountsDistinctRowsWithReversedRowsSharing() {
    // Example G: rows 1 and 5 alike, rows 2 and 3 each other reversed, row 4 alone.
    assertEquals(3, (Examples.g.pattern as PatternSpec.PixelGrid).panelCount())
    assertEquals(1, grid("00", "00", "00").panelCount())
    assertEquals(2, grid("01", "10", "11").panelCount())
    assertEquals(3, grid("011", "110", "010", "000").panelCount())
  }

  @Test
  fun aPaletteListingAWoodTwiceMergesItsCells() {
    // Both entries are one wood, so every row is one strip and the grid is a single panel.
    assertEquals(1, grid("01", "10", "11", palette = listOf("a", "a")).panelCount())
  }
}
