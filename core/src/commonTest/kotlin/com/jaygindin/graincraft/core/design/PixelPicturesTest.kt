package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.Examples.inch
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.fabrication.pixelGridError
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PixelPicturesTest {
  private val woods = listOf("black-walnut", "hard-maple")
  private val thickness = inch(1, 1, 2)

  // Length by width, the edges of the size range and the sizes that round awkwardly.
  private val sizes =
    listOf(
      inch(6) to inch(4),
      inch(36) to inch(4),
      inch(6) to inch(24),
      inch(36) to inch(24),
      inch(16) to inch(12),
      inch(13, 1, 16) to inch(7, 3, 8),
      inch(36) to inch(7, 1, 8),
      inch(16, 1, 2) to inch(12),
    )

  private fun board(size: Pair<Length, Length>) = Dimensions(size.first, size.second, thickness)

  private fun fit(picture: PixelPicture, size: Pair<Length, Length>) =
    fitMotif(picture.motif, board(size), woods)

  private fun PatternSpec.PixelGrid.row(r: Int) = cells.subList(r * columns, (r + 1) * columns)

  private fun count(motif: Motif) = motif.rows.sumOf { row -> row.count { it == 'X' } }

  /** How much of the board the scaled motif spans in its tighter direction. */
  private fun fill(motif: Motif, grid: PatternSpec.PixelGrid): Double {
    val scale = kotlin.math.sqrt(grid.cells.count { it == 1 }.toDouble() / count(motif))
    return maxOf(scale * motif.width / grid.rows, scale * motif.height / grid.columns)
  }

  @Test
  fun everyPictureFitsAndCompilesAcrossTheSizeRange() {
    for (picture in PixelPicture.entries) {
      for (size in sizes) {
        val grid = fit(picture, size)
        assertNull(pixelGridError(grid), "$picture on $size")
        val design = Examples.design(GrainMode.END_GRAIN, board(size), grid)
        val result = DesignCompiler.compile(design, Woods(emptyList()), ShopProfile(), Examples.fmt)
        assertTrue(result is CompileResult.Ok, "$picture on $size: $result")
      }
    }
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
    for (picture in PixelPicture.entries.filter { !it.motif.tiled }) {
      for (size in sizes) {
        // A board whose quarter-inch columns can't hold the motif at four fifths fits it as
        // large as margins allow instead; every board here is long enough along it. The floor:
        // columns step by one, so across alone some count fills h / ceil(5h/4), 0.75 or more for
        // these motifs; where the length is tighter, rows step by about length / width plus one
        // for centring, so the fill stays above w / (ceil(5w/4) + 3), 0.6 for the 9-wide heart.
        val quarterInchColumns = (size.second.nanometres / inch(0, 1, 4).nanometres).toInt()
        if (5 * picture.motif.height > 4 * quarterInchColumns) continue
        val fill = fill(picture.motif, fit(picture, size))
        assertTrue(fill in 0.6..0.8, "$picture on $size fills $fill")
      }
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
  fun aStarOnA16By12BoardTakesTheLargestCellWithinATwentiethOfTheBestFill() {
    // The best fill is 4/5: 45 columns of 4/15" and 60 rows with the star four times (36 of 45
    // across). Within a twentieth of that, the largest cell is 12 columns of 1": 16 rows leave 5
    // beside the 11-wide star, and 15 and 17 rows are equally far from 16", so the shorter wins.
    // Unscaled it fills 9 of 12 across, 3/4 (11 columns would leave under a fifth for the border).
    val grid = fit(PixelPicture.STAR, inch(16) to inch(12))
    assertEquals(12, grid.columns)
    assertEquals(15, grid.rows)
    assertEquals(count(PixelPicture.STAR.motif), grid.cells.count { it == 1 })
  }

  @Test
  fun aStarIsScoredByItsTighterDirection() {
    // On a 16 1/2" x 12" board 12 columns of 1" give 17 rows: 9 of 12 across (3/4) is the fill,
    // within a twentieth of the 4/5 at 45 columns. Scored by the looser direction (11 of 17
    // along) it would fall short and a smaller cell would win.
    val grid = fit(PixelPicture.STAR, inch(16, 1, 2) to inch(12))
    assertEquals(12, grid.columns)
    assertEquals(17, grid.rows)
  }

  @Test
  fun everySinglePictureKeepsTheLengthWithinOneCell() {
    for (picture in PixelPicture.entries.filter { !it.motif.tiled }) {
      for (size in sizes) {
        val grid = fit(picture, size)
        val cell = size.second / grid.columns
        val drift = (cell * grid.rows - size.first).nanometres
        assertTrue(abs(drift) <= cell.nanometres, "$picture on $size: drift $drift, cell $cell")
      }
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
    for (picture in PixelPicture.entries) {
      val grid = fit(picture, inch(36) to inch(7, 1, 8))
      val fitted = (inch(7, 1, 8) / grid.columns) * grid.rows
      assertTrue(fitted <= inch(36), "$picture is $fitted long")
    }
  }

  @Test
  fun everyFittedBoardIsSymmetricEndToEnd() {
    for (picture in PixelPicture.entries) {
      for (size in sizes) {
        val grid = fit(picture, size)
        for (r in 0 until grid.rows) {
          assertEquals(grid.row(grid.rows - 1 - r), grid.row(r), "$picture on $size row $r")
        }
      }
    }
  }

  @Test
  fun aOneWoodPaletteGainsTheFirstDefaultWoodItLacks() {
    val size = inch(16) to inch(12)
    val maple = fitMotif(PixelPicture.HEART.motif, board(size), listOf("hard-maple"))
    assertEquals(listOf("hard-maple", "black-walnut"), maple.palette)
    val walnut = fitMotif(PixelPicture.HEART.motif, board(size), listOf("black-walnut"))
    assertEquals(listOf("black-walnut", "hard-maple"), walnut.palette)
    val three = fitMotif(PixelPicture.HEART.motif, board(size), listOf("a", "b", "c"))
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
    for (picture in PixelPicture.entries) {
      for (row in picture.motif.rows) assertEquals(row, row.reversed(), "$picture")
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
    for (size in sizes.take(4)) assertTrue(picturesFit(board(size)), "$size")
    for (size in
      listOf(
        inch(16) to inch(3),
        inch(16) to inch(25),
        inch(5) to inch(12),
        inch(37) to inch(12),
      )) {
      assertTrue(!picturesFit(board(size)), "$size")
    }
  }
}
