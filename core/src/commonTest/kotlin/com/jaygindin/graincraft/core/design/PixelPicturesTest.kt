package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.Examples.inch
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.fabrication.pixelGridError
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PixelPicturesTest {
  private val woods = listOf("black-walnut", "hard-maple")

  private fun fit(picture: PixelPicture, size: Pair<Length, Length>) =
    fitMotif(picture.motif, pictureBoard(size), woods)

  private fun PatternSpec.PixelGrid.row(r: Int) = cells.subList(r * columns, (r + 1) * columns)

  private fun count(motif: Motif) = motifCellCount(motif)

  @Test
  fun everyPictureFitsAndCompilesAcrossTheSizeRange() {
    for ((name, motif) in pictureMotifs) {
      for (size in pictureSizes) {
        if (!motifFits(motif, pictureBoard(size))) continue
        val grid = fitMotif(motif, pictureBoard(size), woods)
        assertNull(pixelGridError(grid), "$name on $size")
        val result = compileGrid(grid, size)
        assertTrue(result is CompileResult.Ok, "$name on $size: $result")
      }
    }
  }

  @Test
  fun onlyTheStarsMissSweepSizesWhereTheirCellsWouldBeUnderAQuarterInch() {
    // Across, the 21-row star needs 23 quarter-inch columns, 5 3/4", and the 29-row one 31,
    // 7 3/4". Along 6", the 25-wide one needs 27 rows, cells of at most 6/26.5" (0.226").
    val misses = pictureMotifs.flatMap { (name, motif) ->
      pictureSizes.filter { !motifFits(motif, pictureBoard(it)) }.map { name to it }
    }
    val star = listOf(inch(6) to inch(4), inch(36) to inch(4))
    val finer =
      star +
        listOf(
          inch(6) to inch(24),
          inch(13, 1, 16) to inch(7, 3, 8),
          inch(36) to inch(7, 1, 8),
        )
    val expected = star.map { "STAR_OF_DAVID" to it } + finer.map { "STAR_OF_DAVID finer" to it }
    assertEquals(expected.toSet(), misses.toSet())
    assertEquals(expected.size, misses.size)
  }

  @Test
  fun aHeartOnA16By12BoardFillsFourFifthsOfTheWidthInTenColumns() {
    // Ten columns of 1.2" hold the 8-row heart at four fifths, the best fill (20, 30 and 40
    // columns reach it too with smaller cells), and it is the largest cell within a twentieth.
    // 16" / 1.2" = 13.3, so 13 rows (15.6") with 4 cells left along the length, 2 at each end.
    val grid = fit(PixelPicture.HEART, inch(16) to inch(12))
    assertEquals(10, grid.columns)
    assertEquals(13, grid.rows)
    val motifCells = grid.cells.indices.filter { grid.cells[it] == 1 }
    assertEquals(2, motifCells.minOf { it / grid.columns })
    assertEquals(10, motifCells.maxOf { it / grid.columns })
    assertEquals(1, motifCells.minOf { it % grid.columns })
    assertEquals(8, motifCells.maxOf { it % grid.columns })
    assertEquals(count(PixelPicture.HEART.motif), motifCells.size)
  }

  @Test
  fun everySinglePictureFillsAtMostFourFifthsAndAtLeastThreeFifths() {
    // A board whose quarter-inch columns can't hold the motif at four fifths fits it as large as
    // margins allow instead; every board here is long enough along it. The floor: columns step by
    // one, so across alone some count fills h / ceil(5h/4), 0.75 or more for these motifs; where
    // the length is tighter, rows step by about length / width plus one for centring, so the fill
    // stays above w / (ceil(5w/4) + 3), 0.6 for the 9-wide heart.
    val atFourFifths =
      sweptPictures(woods).filter {
        val quarterInchColumns = (it.size.second.nanometres / inch(0, 1, 4).nanometres).toInt()
        !it.motif.tiled && 5 * it.motif.height <= 4 * quarterInchColumns
      }
    for (swept in atFourFifths) {
      val fill = pictureFill(swept.motif, swept.grid)
      assertTrue(fill in 0.6..0.8, "${swept.name} on ${swept.size} fills $fill")
    }
  }

  @Test
  fun aMotifShrinksTheCellRatherThanLengthenTheBoard() {
    val grid = fit(PixelPicture.ANCHOR, inch(6) to inch(4))
    val cell = inch(4) / grid.columns
    val drift = (cell * grid.rows - inch(6)).nanometres
    assertTrue(kotlin.math.abs(drift) <= cell.nanometres, "drift $drift for cell $cell")
  }

  @Test
  fun aStarOfDavidOnA16By12BoardTakesTheLargestCellThatFillsFourFifths() {
    // The 21-row star fills at most four fifths across from 27 columns (5 x 21 <= 4 x 27), and
    // doubled it would need 53, more than the 48 quarter-inch columns, so it is unscaled and 27
    // columns (cell 4/9") fill the most, 21/27. 16" is 36 cells, which leave 17 beside the 19-wide
    // star; 35 and 37 rows are a cell either side of 16" (35 is 11,288,885 nm short, just under the
    // 11,288,889 nm cell), so the shorter wins.
    val grid = fit(PixelPicture.STAR_OF_DAVID, inch(16) to inch(12))
    assertEquals(27, grid.columns)
    assertEquals(35, grid.rows)
    assertEquals(count(PixelPicture.STAR_OF_DAVID.motif), grid.cells.count { it == 1 })
  }

  @Test
  fun theFinerStarOnA16By12BoardIs1813Pieces() {
    // The 29-row star fills at most four fifths across from 37 columns (5 x 29 <= 4 x 37); doubled
    // it would need 73. 16" in cells of 12/37" is 49.3, and 49 rows leave 24 beside the 25-wide
    // star, even, so 37 x 49 cells, each a piece to glue up.
    val grid =
      fitMotif(PixelPicture.STAR_OF_DAVID.finer!!, pictureBoard(inch(16) to inch(12)), woods)
    assertEquals(37, grid.columns)
    assertEquals(49, grid.rows)
    assertEquals(1813, pieceCount(grid))
  }

  @Test
  fun theStarsAreTheirStatedSizesAndSymmetricBothWays() {
    val star = PixelPicture.STAR_OF_DAVID
    val finer = star.finer!!
    assertEquals(19 to 21, star.motif.width to star.motif.height)
    assertEquals(25 to 29, finer.width to finer.height)
    for (motif in listOf(star.motif, finer)) {
      assertTrue(!motif.tiled)
      assertEquals(motif.rows.reversed(), motif.rows, "top-bottom")
      for (row in motif.rows) assertEquals(row.reversed(), row, "left-right")
    }
    assertEquals(listOf(star), PixelPicture.entries.filter { it.finer != null })
  }

  @Test
  fun thePicturesAreInTheirCardOrder() {
    assertEquals(
      listOf("A heart", "Hearts", "A Star of David", "Diamonds", "An anchor"),
      PixelPicture.entries.map { it.title },
    )
  }

  @Test
  fun diamondsTileWithAOneCellGap() {
    val tile = PixelPicture.DIAMONDS.motif
    assertEquals(listOf("..X..", ".XXX.", "XXXXX", ".XXX.", "..X.."), tile.rows)
    assertTrue(tile.tiled)
    // Tiles keep the cell near 1/2": 24 columns across 12", and 32 rows along 16" would leave 3
    // beside 5 tiles of 5 with 4 gaps (29), so 31 and 33 tie and the shorter wins, leaving 2.
    // Across, 24 columns hold 3 tiles with their gaps (23 / 6).
    val grid = fit(PixelPicture.DIAMONDS, inch(16) to inch(12))
    assertEquals(24, grid.columns)
    assertEquals(31, grid.rows)
    assertEquals(5 * 3 * count(tile), grid.cells.count { it == 1 })
  }

  @Test
  fun motifFitsOnlyWhereEveryCellIsAQuarterInchOrMore() {
    val star = PixelPicture.STAR_OF_DAVID
    assertTrue(motifFits(star.motif, pictureBoard(inch(16) to inch(12))))
    assertTrue(motifFits(star.finer!!, pictureBoard(inch(16) to inch(12))))
    // 7" holds 28 quarter-inch columns: the 21-row star with its margins needs 23 (cells of
    // 0.304"), the 29-row one 31, whose cells would be 7/31 = 0.226".
    assertTrue(motifFits(star.motif, pictureBoard(inch(16) to inch(7))))
    assertTrue(!motifFits(star.finer!!, pictureBoard(inch(16) to inch(7))))
    // 5 1/2" holds 22 columns, one short of the 21-row star's 23.
    assertTrue(!motifFits(star.motif, pictureBoard(inch(16) to inch(5, 1, 2))))
    // Outside the size range nothing fits.
    assertTrue(!motifFits(PixelPicture.HEART.motif, pictureBoard(inch(16) to inch(3))))
  }

  @Test
  fun motifFitsIsFalseWhereFittingWouldLengthenTheBoard() {
    // A 30-cell bar needs 32 rows along 6": cells of 3/16", under a quarter inch. Fitting falls
    // back to quarter-inch cells and lengthens the board to 8"; motifFits says no instead.
    val bar = Motif(listOf("X".repeat(30)), tiled = false)
    val board = pictureBoard(inch(6) to inch(24))
    assertTrue(!motifFits(bar, board))
    assertEquals(32, fitMotif(bar, board, woods).rows)
  }

  @Test
  fun everySinglePictureKeepsTheLengthWithinOneCell() {
    for (swept in sweptPictures(woods).filter { !it.motif.tiled }) {
      val (size, grid) = swept.size to swept.grid
      val cell = size.second / grid.columns
      val drift = (cell * grid.rows - size.first).nanometres
      assertTrue(abs(drift) <= cell.nanometres, "${swept.name} on $size: drift $drift, cell $cell")
    }
  }

  @Test
  fun aHeartOnA6By24BoardIsDoubledIn93Columns() {
    // The length is the tighter way. Unscaled, 13 rows at best fill 9/13 = 0.69, more than a
    // twentieth under the 18/24 = 0.75 of the heart doubled in 24 rows (5 x 18 <= 4 x 24, leftover
    // 6). 24 rows within one cell of 6" need a cell from 6/25" to 6/23", so 92 to 96 columns. At
    // 92 the cell rounds up to 6,626,087 nm and 24 cells overshoot 6" by 6,626,088 nm, one
    // nanometre too many; 93 columns (cell 6,554,839 nm, 24 rows = 6.19") is the largest cell.
    val grid = fit(PixelPicture.HEART, inch(6) to inch(24))
    assertEquals(93, grid.columns)
    assertEquals(24, grid.rows)
    val motifCells = grid.cells.indices.filter { grid.cells[it] == 1 }
    assertEquals(4 * count(PixelPicture.HEART.motif), motifCells.size)
    assertEquals(3, motifCells.minOf { it / grid.columns })
    assertEquals(20, motifCells.maxOf { it / grid.columns })
    assertEquals(38, motifCells.minOf { it % grid.columns })
    assertEquals(53, motifCells.maxOf { it % grid.columns })
  }

  @Test
  fun anOddLeftoverAlongTheLengthMovesOneRowTowardsTheShorterBoard() {
    // 16 1/2" in 1.2" cells is 13.75, so 14 rows, which leave 5 beside the 9-wide heart; 13 rows
    // (15.6") are nearer than 15 (18").
    assertEquals(13, fit(PixelPicture.HEART, inch(16, 1, 2) to inch(12)).rows)
  }

  @Test
  fun fittedLengthNeverPassesThirtySixInches() {
    for (swept in sweptPictures(woods).filter { it.size == inch(36) to inch(7, 1, 8) }) {
      val grid = swept.grid
      val fitted = (inch(7, 1, 8) / grid.columns) * grid.rows
      assertTrue(fitted <= inch(36), "${swept.name} is $fitted long")
    }
  }

  @Test
  fun everyFittedBoardIsSymmetricEndToEnd() {
    for (swept in sweptPictures(woods)) {
      val grid = swept.grid
      for (r in 0 until grid.rows) {
        assertEquals(grid.row(grid.rows - 1 - r), grid.row(r), "${swept.name} on ${swept.size}")
      }
    }
  }

  @Test
  fun aOneWoodPaletteGainsTheFirstDefaultWoodItLacks() {
    val size = inch(16) to inch(12)
    val maple = fitMotif(PixelPicture.HEART.motif, pictureBoard(size), listOf("hard-maple"))
    assertEquals(listOf("hard-maple", "black-walnut"), maple.palette)
    val walnut = fitMotif(PixelPicture.HEART.motif, pictureBoard(size), listOf("black-walnut"))
    assertEquals(listOf("black-walnut", "hard-maple"), walnut.palette)
    val three = fitMotif(PixelPicture.HEART.motif, pictureBoard(size), listOf("a", "b", "c"))
    assertEquals(listOf("a", "b", "c"), three.palette)
  }

  @Test
  fun tilesRepeatWithAOneCellGap() {
    val tile = PixelPicture.HEARTS.motif
    val grid = fit(PixelPicture.HEARTS, inch(16) to inch(12))
    val along = (grid.rows - 1) / (tile.width + 1)
    val across = (grid.columns - 1) / (tile.height + 1)
    assertEquals(along * across * count(tile), grid.cells.count { it == 1 })
  }

  @Test
  fun everySingleMotifIsLeftRightSymmetric() {
    for ((name, motif) in pictureMotifs) {
      for (row in motif.rows) assertEquals(row, row.reversed(), name)
    }
  }

  @Test
  fun aMotifRejectsRaggedRowsAndOtherCharacters() {
    assertFailsWith<IllegalArgumentException> { Motif(listOf("XX", "X"), tiled = false) }
    assertFailsWith<IllegalArgumentException> { Motif(listOf("XY"), tiled = false) }
    assertFailsWith<IllegalArgumentException> { Motif(emptyList(), tiled = false) }
    assertFailsWith<IllegalArgumentException> { Motif(listOf(""), tiled = false) }
  }

  @Test
  fun picturesFitOnlyBoardsInsideTheSizeRange() {
    for (size in pictureSizes.take(4)) assertTrue(picturesFit(pictureBoard(size)), "$size")
    for (size in
      listOf(
        inch(16) to inch(3),
        inch(16) to inch(25),
        inch(5) to inch(12),
        inch(37) to inch(12),
      )) {
      assertTrue(!picturesFit(pictureBoard(size)), "$size")
    }
  }
}
