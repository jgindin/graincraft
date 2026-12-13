package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.Examples.inch
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.fabrication.pixelGridError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PixelInitialsTest {
  private val woods = listOf("black-walnut", "hard-maple")

  private val heart =
    listOf(".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X...", ".......")

  @Test
  fun everyLetterIsFiveBySevenAndNotBlank() {
    for (letter in 'A'..'Z') {
      val motif = assertNotNull(initialsMotif(letter.toString()), "$letter")
      assertEquals(5, motif.width, "$letter")
      assertEquals(7, motif.height, "$letter")
      assertTrue(motif.rows.any { 'X' in it }, "$letter is blank")
    }
  }

  @Test
  fun everyLetterIsDistinct() {
    val drawings = ('A'..'Z').map { assertNotNull(initialsMotif(it.toString())).rows }
    assertEquals(26, drawings.toSet().size)
  }

  @Test
  fun initialsDropOtherCharactersAndKeepThree() {
    assertEquals("JG", initialsLetters("j.g 2é", 3))
    assertEquals("ABC", initialsLetters("abcd", 3))
  }

  @Test
  fun emptyInitialsAreNull() {
    assertNull(initialsMotif("12"))
    assertNull(initialsAndHeartMotif("J", ""))
    assertNull(initialsAndHeartMotif("", "G"))
  }

  @Test
  fun jgIsElevenBySevenWithAGapColumn() {
    val motif = assertNotNull(initialsMotif("JG"))
    assertEquals(11, motif.width)
    assertEquals(7, motif.height)
    assertTrue(motif.rows.all { it[5] == '.' })
    assertTrue(!motif.tiled)
  }

  @Test
  fun jHeartGIsNineteenBySeven() {
    val motif = assertNotNull(initialsAndHeartMotif("j", "g"))
    assertEquals(19, motif.width)
    assertEquals(7, motif.height)
    assertEquals(heart, motif.rows.map { it.substring(6, 13) })
    assertTrue(motif.rows.all { it[5] == '.' && it[13] == '.' })
    assertTrue(!motif.tiled)
  }

  @Test
  fun lettersReadLeftToRightNotMirrored() {
    val j = assertNotNull(initialsMotif("J")).rows
    assertEquals("X..X.", j[5])
    assertEquals("..XXX", j[0])
  }

  @Test
  fun initialsFitAndCompileAcrossTheSizeRange() {
    val motifs =
      listOf(initialsMotif("JG"), initialsMotif("WMW"), initialsAndHeartMotif("J", "G")).map {
        assertNotNull(it)
      }
    for (motif in motifs) {
      for (size in pictureSizes) {
        val grid = fitMotif(motif, pictureBoard(size), woods)
        assertNull(pixelGridError(grid), "${motif.width} on $size")
        val result = compileGrid(grid, size)
        assertTrue(result is CompileResult.Ok, "${motif.width} on $size: $result")
      }
    }
  }

  @Test
  fun jHeartROnAn18By12BoardIsSeventeenColumnsUnscaled() {
    // The length is the tighter way for 19 x 7. The best fill is doubled in 32 columns of 3/8"
    // (48 rows, 38/48 = 0.79), but unscaled in 17 columns of 12/17" is within a twentieth with
    // a cell nearly twice as big: 18" / (12/17") = 25.5, so 26 rows, whose leftover 7 is odd, and
    // 25 rows (leftover 6) are as near; 5 x 19 <= 4 x 25, filling 19/25 = 0.76. No larger cell
    // qualifies: 16 columns give 24 rows, odd leftover, then 23 rows, where 5 x 19 > 4 x 23.
    val motif = assertNotNull(initialsAndHeartMotif("J", "R"))
    val grid = fitMotif(motif, pictureBoard(inch(18) to inch(12)), woods)
    assertEquals(17, grid.columns)
    assertEquals(25, grid.rows)
    val motifCells = grid.cells.indices.filter { grid.cells[it] == 1 }
    assertEquals(motifCellCount(motif), motifCells.size)
    assertEquals(3, motifCells.minOf { it / grid.columns })
    assertEquals(21, motifCells.maxOf { it / grid.columns })
    assertEquals(5, motifCells.minOf { it % grid.columns })
    assertEquals(11, motifCells.maxOf { it % grid.columns })
  }

  @Test
  fun initialsFillAtMostFourFifthsAndAtLeastThreeFifths() {
    // Seven rows tall, every initials motif holds four fifths across at a quarter inch on any
    // board 4" wide or more, so no size here falls back.
    val motifs =
      listOf("J", "JG", "WMW").map { assertNotNull(initialsMotif(it)) } +
        assertNotNull(initialsAndHeartMotif("J", "G"))
    for (motif in motifs) {
      for (size in pictureSizes) {
        val fill = pictureFill(motif, fitMotif(motif, pictureBoard(size), woods))
        assertTrue(fill in 0.6..0.8, "${motif.width} on $size fills $fill")
      }
    }
  }
}
