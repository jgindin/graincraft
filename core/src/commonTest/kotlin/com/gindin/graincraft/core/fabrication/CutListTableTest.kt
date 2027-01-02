package com.gindin.graincraft.core.fabrication

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.Examples.inch
import com.gindin.graincraft.core.recipe.BevelRip
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CutListTableTest {
  private val woods = Woods(emptyList())

  private fun part(stock: Nominal?, laminated: Boolean = false) =
    CutPart(
      speciesId = "black-walnut",
      count = 3,
      width = inch(1, 1, 2),
      height = inch(1, 9, 16),
      length = inch(23),
      stock = stock,
      fromThickness = inch(1, 9, 16),
      ripWidth = inch(1, 1, 2),
      laminated = laminated,
      panelNames = listOf("1A", "1B"),
      orientation = PartOrientation.CHEAPEST,
    )

  @Test
  fun headersNameWhatEachSizeMeans() {
    val table = cutListTable(emptyList(), woods, Examples.fmt)
    assertEquals(listOf("Wood", "Qty", "Size (W × H × L)", "Mill from", "Panels"), table.headers)
    assertTrue("W" in table.legend && "H" in table.legend && "L" in table.legend)
  }

  @Test
  fun aStockedPartSaysWhatToMillItFrom() {
    val row = cutListTable(listOf(part(Nominal.EIGHT_QUARTER)), woods, Examples.fmt).rows.single()
    assertEquals("black-walnut", row.speciesId)
    assertEquals(
      listOf(
        "Black Walnut",
        "3",
        """1-1/2" × 1-9/16" × 23"""",
        "8/4 stock, 1-9/16\" thick, rip 1-1/2\"",
        "1A, 1B",
      ),
      row.cells,
    )
  }

  @Test
  fun aLaminatedPartSaysItIsGluedFromTwoBoards() {
    val row =
      cutListTable(listOf(part(Nominal.EIGHT_QUARTER, laminated = true)), woods, Examples.fmt)
        .rows
        .single()
    assertEquals("""1-1/2" × 1-9/16" × 23", glued from two boards""", row.cells[2])
  }

  @Test
  fun aPartNoStockFitsSaysToLaminateOrBuyThicker() {
    val row = cutListTable(listOf(part(null)), woods, Examples.fmt).rows.single()
    assertEquals("No stock is thick enough: laminate or buy thicker stock", row.cells[3])
  }

  private fun millFrom(stock: Nominal?, vararg fromPieces: PartFromPieces): String =
    cutListTable(listOf(part(stock)), woods, Examples.fmt, fromPieces.toList())
      .rows
      .single()
      .cells[3]

  @Test
  fun aPartWhollyFromPiecesNamesThem() {
    val labels = listOf("WAL 14", "WAL 20")
    assertEquals("WAL 9", millFrom(null, PartFromPieces(listOf("WAL 9"), someToBuy = false)))
    assertEquals(
      "WAL 14, WAL 20",
      millFrom(Nominal.EIGHT_QUARTER, PartFromPieces(labels, someToBuy = false)),
    )
  }

  @Test
  fun aPartPartlyFromPiecesNamesThemAndThenTheStockForTheRest() {
    val some = PartFromPieces(listOf("WAL 9", "WAL 14"), someToBuy = true)
    assertEquals(
      """WAL 9, WAL 14, and the rest from 8/4 stock, 1-9/16" thick, rip 1-1/2"""",
      millFrom(Nominal.EIGHT_QUARTER, some),
    )
    assertEquals(
      "WAL 9, WAL 14. For the rest, no stock is thick enough: laminate or buy thicker stock",
      millFrom(null, some),
    )
  }

  @Test
  fun aPartWithNothingFromPiecesSaysWhatItSaysWithoutAPlan() {
    for (stock in listOf(null, Nominal.EIGHT_QUARTER)) {
      assertEquals(millFrom(stock), millFrom(stock, PartFromPieces(emptyList(), someToBuy = true)))
    }
  }

  @Test
  fun aBevelledBlankIsSizedToTheSixtyFourth() {
    val blank =
      part(Nominal.FIVE_QUARTER)
        .copy(
          count = 1,
          width = Length(248_895_568),
          height = Length(21_997_045),
          length = inch(19, 1, 2),
          fromThickness = Length(21_997_045),
          ripWidth = Length(248_895_568),
          bevel = BevelRip(30.0, Length(29_066_174), stockOnEdge = false),
        )
    val row = cutListTable(listOf(blank), woods, Examples.fmt).rows.single()
    assertEquals("""9-51/64" (9.799") × 55/64" (0.866") × 19-1/2"""", row.cells[2])
    assertEquals("""5/4 stock, 55/64" (0.866") thick, rip 9-51/64" (9.799")""", row.cells[3])
  }

  @Test
  fun aStripOffTheRulersMarksIsShownToTheSixtyFourth() {
    // 17 equal strips on a 12" board are 45/64" each: shown as 11/16", they come out 1/4" short.
    val strip =
      part(Nominal.FOUR_QUARTER).copy(width = inch(0, 45, 64), fromThickness = inch(0, 45, 64))
    val row = cutListTable(listOf(strip), woods, Examples.fmt).rows.single()
    assertEquals("""45/64" × 1-9/16" × 23"""", row.cells[2])
    assertEquals("""4/4 stock, 45/64" thick, rip 1-1/2"""", row.cells[3])
  }
}
