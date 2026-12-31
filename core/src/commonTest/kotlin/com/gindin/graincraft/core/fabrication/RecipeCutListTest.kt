package com.gindin.graincraft.core.fabrication

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.geometry.Polygon
import com.gindin.graincraft.core.patterns.build
import com.gindin.graincraft.core.recipe.MilledPart
import com.gindin.graincraft.core.recipe.Recipe
import com.gindin.graincraft.core.recipe.SourceStrip
import com.gindin.graincraft.core.recipe.Step
import com.gindin.graincraft.core.recipe.StripRole
import com.gindin.graincraft.core.recipe.View
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecipeCutListTest {
  private val profile = ShopProfile()

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun recipeParts(design: BoardDesign): List<CutPart> =
    cutListOf(build(design.grainMode, design.finished, design.pattern, profile).recipe, profile)

  private val partsA by lazy { recipeParts(Examples.a) }
  private val partsB by lazy { recipeParts(Examples.b) }
  private val partsC by lazy { recipeParts(Examples.c) }

  private fun part(
    speciesId: String,
    count: Int,
    width: Length,
    height: Length,
    length: Length,
    stock: Nominal?,
    fromThickness: Length,
    ripWidth: Length,
    panelNames: List<String>,
    laminated: Boolean = false,
  ) =
    CutPart(
      speciesId,
      count,
      width,
      height,
      length,
      stock,
      fromThickness,
      ripWidth,
      laminated,
      panelNames,
      PartOrientation.CHEAPEST,
    )

  /** The rows of an edge-grain top, whose parts all stand on edge. */
  private fun List<CutPart>.edgeOn() = map { it.copy(orientation = PartOrientation.EDGE_ON) }

  private fun assertLumber(expected: List<Pair<String, Double>>, total: Double, actual: Lumber) {
    assertEquals(expected.map { it.first }, actual.bySpecies.map { it.speciesId })
    expected.zip(actual.bySpecies).forEach { (e, a) ->
      assertEquals(e.second, a.boardFeet, 1e-6, "board feet for ${e.first}")
    }
    assertEquals(total, actual.total, 1e-6, "total board feet")
  }

  /** An edge-grain board whose 2-1/2" middle strip is laminated from two boards. */
  private val laminated =
    Examples.design(
      GrainMode.EDGE_GRAIN,
      Dimensions(inch(16), inch(5, 1, 2), inch(1, 1, 4)),
      PatternSpec.Stripes(
        listOf(
          Strip("black-walnut", inch(1, 1, 2)),
          Strip("hard-maple", inch(2, 1, 2)),
          Strip("black-walnut", inch(1, 1, 2)),
        ),
      ),
    )

  /** A laminated outer strip milled an odd number of nanometres wide. */
  private val oddNanometre =
    Examples.design(
      GrainMode.EDGE_GRAIN,
      Dimensions(inch(16), inch(4, 1, 64), inch(1, 1, 4)),
      PatternSpec.Stripes(
        listOf(Strip("black-walnut", inch(2)), Strip("american-cherry", inch(2, 1, 64))),
      ),
    )

  @Test
  fun laminatedMiddleStrip() {
    val h = inch(1, 5, 16)
    val l = inch(18)
    val walnut = inch(1, 5, 8)
    val half = inch(1, 1, 4)
    val parts = recipeParts(laminated)
    assertEquals(
      listOf(
          part("black-walnut", 2, walnut, h, l, Nominal.EIGHT_QUARTER, walnut, h, listOf("1")),
          part(
            "hard-maple",
            2,
            half,
            h,
            l,
            Nominal.SIX_QUARTER,
            half,
            h,
            listOf("1"),
            laminated = true,
          ),
        )
        .edgeOn(),
      parts,
    )
    // 2 x 2 x (1-5/16 + 1/8) x 18 / 144 x 1.3, and the maple from 6/4 at 1-1/2.
    assertLumber(
      listOf("black-walnut" to 0.934375, "hard-maple" to 0.700781),
      1.635156,
      lumber(parts, profile),
    )
  }

  @Test
  fun oddNanometreLaminationsAreTwoParts() {
    val h = inch(1, 5, 16)
    val l = inch(18)
    // The outer walnut is milled 2-1/8 and halved; the cherry, 2-9/64, is an odd number of
    // nanometres, so its first half takes the extra one.
    val walnut = inch(1, 1, 16)
    val cherry = inch(2, 9, 64).nanometres
    assertEquals(1L, cherry % 2)
    val first = Length((cherry + 1) / 2)
    val second = Length(cherry / 2)
    val six = Nominal.SIX_QUARTER
    val names = listOf("1")
    val parts = recipeParts(oddNanometre)
    assertEquals(
      listOf(
          part("black-walnut", 2, walnut, h, l, Nominal.FIVE_QUARTER, walnut, h, names, true),
          part("american-cherry", 1, first, h, l, six, first, h, names, laminated = true),
          part("american-cherry", 1, second, h, l, six, second, h, names, laminated = true),
        )
        .edgeOn(),
      parts,
    )
    assertLumber(
      listOf("black-walnut" to 0.583984, "american-cherry" to 0.700781),
      1.284766,
      lumber(parts, profile),
    )
  }

  @Test
  fun anEdgeGrainStripAsThickAsTheThickestStockIsNotLaminated() {
    val design =
      Examples.design(
        GrainMode.EDGE_GRAIN,
        Dimensions(inch(16), inch(6), inch(1, 1, 4)),
        PatternSpec.Stripes(
          listOf(
            Strip("black-walnut", inch(2)),
            Strip("hard-maple", inch(1, 3, 4)),
            Strip("black-walnut", inch(2, 1, 4)),
          ),
        ),
      )
    val maple = recipeParts(design).single { it.speciesId == "hard-maple" }
    assertEquals(1, maple.count)
    assertEquals(false, maple.laminated)
    assertEquals(Nominal.EIGHT_QUARTER, maple.stock)
  }

  @Test
  fun exampleAParts() {
    val h = inch(1, 9, 16)
    val l = inch(23)
    val names = listOf("1A", "1B")
    val e8 = Nominal.EIGHT_QUARTER
    assertEquals(
      listOf(
        part("black-walnut", 1, inch(1, 5, 8), h, l, e8, inch(1, 5, 8), h, listOf("1A")),
        part("hard-maple", 3, inch(1, 1, 2), h, l, e8, h, inch(1, 1, 2), names),
        part("black-walnut", 3, inch(1, 1, 2), h, l, e8, h, inch(1, 1, 2), names),
        part("hard-maple", 1, inch(1, 5, 8), h, l, e8, inch(1, 5, 8), h, listOf("1B")),
      ),
      partsA,
    )
  }

  @Test
  fun exampleALumber() {
    val lumber = lumber(partsA, profile)
    assertLumber(listOf("black-walnut" to 2.725260, "hard-maple" to 2.725260), 5.450521, lumber)
    assertEquals(listOf("2.7 BF", "2.7 BF"), lumber.bySpecies.map { formatBoardFeet(it.boardFeet) })
    assertEquals("5.5 BF", formatBoardFeet(lumber.total))
  }

  @Test
  fun exampleBParts() {
    val h = inch(1, 5, 16)
    val l = inch(18)
    val e8 = Nominal.EIGHT_QUARTER
    val walnut = inch(1, 5, 8)
    val cherry = inch(1, 1, 2)
    val maple = inch(0, 3, 4)
    val names = listOf("1")
    assertEquals(
      listOf(
          part("black-walnut", 2, walnut, h, l, e8, walnut, h, names),
          part("hard-maple", 3, maple, h, l, Nominal.FOUR_QUARTER, maple, h, names),
          part("american-cherry", 2, cherry, h, l, e8, cherry, h, names),
        )
        .edgeOn(),
      partsB,
    )
  }

  @Test
  fun exampleBLumber() {
    val lumber = lumber(partsB, profile)
    assertLumber(
      listOf("black-walnut" to 0.934375, "hard-maple" to 0.700781, "american-cherry" to 0.934375),
      2.569531,
      lumber,
    )
    assertEquals(
      listOf("0.9 BF", "0.7 BF", "0.9 BF"),
      lumber.bySpecies.map { formatBoardFeet(it.boardFeet) },
    )
    assertEquals("2.6 BF", formatBoardFeet(lumber.total))
  }

  @Test
  fun exampleCParts() {
    val h = inch(1, 9, 16)
    val l = inch(19, 1, 2)
    val e8 = Nominal.EIGHT_QUARTER
    val mortar = inch(0, 1, 4)
    val names = listOf("1A", "1B")
    val boardH = inch(0, 5, 16)
    val boardL = inch(17, 3, 4)
    assertEquals(
      listOf(
        part("american-cherry", 5, inch(3), h, l, e8, h, inch(3), names),
        part("hard-maple", 4, mortar, h, l, e8, h, mortar, names),
        part(
          "hard-maple",
          2,
          inch(8),
          boardH,
          boardL,
          Nominal.FOUR_QUARTER,
          boardH,
          inch(8),
          listOf("MA", "MB"),
        ),
      ),
      partsC,
    )
  }

  @Test
  fun exampleCLumber() {
    val lumber = lumber(partsC, profile)
    assertLumber(listOf("american-cherry" to 5.501302, "hard-maple" to 3.132075), 8.633377, lumber)
    assertEquals(listOf("5.5 BF", "3.1 BF"), lumber.bySpecies.map { formatBoardFeet(it.boardFeet) })
    assertEquals("8.6 BF", formatBoardFeet(lumber.total))
  }

  @Test
  fun eachThicknessOfASpeciesIsItsOwnLine() {
    val byStock = lumber(partsC, profile).byStock
    // Mortar strips: 4 x 2 x (1/4 + 1/8) x 19-1/2 / 144 x 1.3 of 8/4, and mortar boards:
    // 2 x 1 x (8 + 1/8) x 17-3/4 / 144 x 1.3 of 4/4.
    val expected =
      listOf(
        Triple("american-cherry", Nominal.EIGHT_QUARTER, 5.501302),
        Triple("hard-maple", Nominal.FOUR_QUARTER, 2.603950),
        Triple("hard-maple", Nominal.EIGHT_QUARTER, 0.528125),
      )
    assertEquals(
      expected.map { it.first to it.second },
      byStock.map { it.speciesId to it.stock },
    )
    expected.zip(byStock).forEach { (e, a) -> assertEquals(e.third, a.boardFeet, 1e-6) }
  }

  @Test
  fun partsNoStockFitsAreALineOfTheirOwnAfterTheRest() {
    val thick = cutListOf(singlePart(View.END_GRAIN_FACE, inch(2), inch(2, 1, 2)), profile).single()
    val thin = thick.copy(stock = Nominal.FOUR_QUARTER, fromThickness = inch(0, 3, 4))
    val byStock = lumber(listOf(thick, thin), profile).byStock
    assertEquals(listOf("4/4", "laminated or thicker"), byStock.map { it.stockLabel })
    assertEquals(2 * 2.625 * 20 / 144 * 1.3, byStock.last().boardFeet, 1e-9)
  }

  /** One milled part in a recipe of the given view, with `count` strips. */
  private fun singlePart(
    view: View,
    width: Length,
    height: Length,
    count: Int = 1,
    laminated: Boolean = false,
  ): Recipe {
    val strips =
      List(count) { i ->
        val profile =
          Polygon.rect(0.0, 0.0, width.nanometres.toDouble(), height.nanometres.toDouble())
        SourceStrip(i, "cherry", profile, StripRole.PLAIN, 0, 0, laminationIndex = i)
      }
    val part = MilledPart("cherry", count, width, height, inch(20), strips, listOf("1"), laminated)
    return Recipe(listOf(Step.Mill(listOf(part))), "1", view)
  }

  @Test
  fun thinStripsAreRippedFromThickStock() {
    val parts = cutListOf(singlePart(View.END_GRAIN_FACE, inch(0, 1, 4), inch(1, 9, 16)), profile)
    val p = parts.single()
    assertEquals(Nominal.EIGHT_QUARTER, p.stock)
    assertEquals(inch(1, 9, 16), p.fromThickness)
    assertEquals(inch(0, 1, 4), p.ripWidth)
    assertEquals(false, p.laminated)
  }

  @Test
  fun tooThickBothWays() {
    val parts = cutListOf(singlePart(View.END_GRAIN_FACE, inch(2), inch(2, 1, 2)), profile)
    val p = parts.single()
    assertNull(p.stock)
    assertEquals(inch(2), p.fromThickness)
    assertEquals(inch(2, 1, 2), p.ripWidth)
    // Priced as 2" stock: 2 x (2-1/2 + 1/8) x 20 / 144 x 1.3.
    assertEquals(2 * 2.625 * 20 / 144 * 1.3, lumber(parts, profile).total, 1e-9)
  }

  @Test
  fun tooThickPricesTheNextQuarterInch() {
    val parts = cutListOf(singlePart(View.END_GRAIN_FACE, inch(2, 1, 8), inch(3)), profile)
    assertNull(parts.single().stock)
    // 2-1/8 rounds up to 2-1/4: 2.25 x (3 + 1/8) x 20 / 144 x 1.3.
    assertEquals(2.25 * 3.125 * 20 / 144 * 1.3, lumber(parts, profile).total, 1e-9)
  }

  @Test
  fun formatRoundsHalfUp() {
    assertEquals("0.3 BF", formatBoardFeet(0.25))
    assertEquals("0.2 BF", formatBoardFeet(0.249999))
    assertEquals("12.0 BF", formatBoardFeet(11.96))
    assertEquals("0.4 BF", formatBoardFeet(0.35))
    assertEquals("0.0 BF", formatBoardFeet(0.0))
  }

  @Test
  fun wideEdgeGrainStripIsTwoLaminations() {
    val height = inch(1, 5, 16)
    val half = inch(1, 1, 4)
    val recipe = singlePart(View.EDGE_GRAIN_TOP, half, height, count = 2, laminated = true)
    assertEquals(
      listOf(
          part(
            "cherry",
            2,
            half,
            height,
            inch(20),
            Nominal.SIX_QUARTER,
            half,
            height,
            listOf("1"),
            laminated = true,
          ),
        )
        .edgeOn(),
      cutListOf(recipe, profile),
    )
  }

  @Test
  fun edgeGrainStripTakesItsWidthFromTheStockThickness() {
    // Ripping 1-3/4 x 1-5/16 from 6/4 stock would be cheaper, but an edge-grain face must show
    // the strip's edge, so its width is the stock's thickness.
    val parts = cutListOf(singlePart(View.EDGE_GRAIN_TOP, inch(1, 3, 4), inch(1, 5, 16)), profile)
    val p = parts.single()
    assertEquals(Nominal.EIGHT_QUARTER, p.stock)
    assertEquals(inch(1, 3, 4), p.fromThickness)
    assertEquals(inch(1, 5, 16), p.ripWidth)
    assertEquals(false, p.laminated)
  }
}
