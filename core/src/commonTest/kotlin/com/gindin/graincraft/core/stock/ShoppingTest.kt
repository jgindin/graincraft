package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val WALNUT = "black-walnut"
private const val MAPLE = "hard-maple"

class ShoppingTest {
  private val profile = ShopProfile()

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun flat(id: Int, width: Length, height: Length, length: Length, wood: String = WALNUT) =
    StripNeed(id, wood, width, height, length, PartOrientation.FLAT, listOf("1"))

  @Test
  fun exampleY() {
    val plan = planLumber(stripsFor(Examples.a), listOf(PlanExamples.wal20), profile)
    val shopping = shoppingFor(plan.unplaced, profile)
    assertEquals(listOf(WALNUT, MAPLE), shopping.lines.map { it.lumber.speciesId })
    for (line in shopping.lines) {
      assertEquals(Nominal.EIGHT_QUARTER, line.lumber.stock)
      assertEquals(2.725, line.lumber.boardFeet, 1e-3)
      assertEquals(inch(1, 13, 16), line.minWidth)
      assertEquals(inch(23), line.minLength)
    }
    assertEquals(5.45, shopping.total, 2e-3)
  }

  @Test
  fun nothingPlacedIsTodaysLumber() {
    for (design in PlanExamples.buildable) {
      val compiled = compiled(design)
      val plan = planLumber(stripsOf(compiled.cutList), emptyList(), profile)
      val shopping = shoppingFor(plan.unplaced, profile)
      assertEquals(compiled.lumber.byStock, shopping.lines.map { it.lumber }, "${design.pattern}")
      assertEquals(compiled.lumber.total, shopping.total, "${design.pattern}")
    }
  }

  @Test
  fun eachLineHasTheSmallestBoardForItsOwnStrips() {
    val strips =
      listOf(
        flat(0, inch(2), inch(0, 3, 4), inch(30)),
        flat(1, inch(3), inch(0, 3, 4), inch(12)),
        flat(2, inch(5), inch(1, 3, 4), inch(18)),
        flat(3, inch(4), inch(0, 3, 4), inch(40), MAPLE),
      )
    assertEquals(
      listOf(
        Triple(Nominal.FOUR_QUARTER, inch(3, 1, 4), inch(30)),
        Triple(Nominal.EIGHT_QUARTER, inch(5, 1, 4), inch(18)),
        Triple(Nominal.FOUR_QUARTER, inch(4, 1, 4), inch(40)),
      ),
      shoppingFor(strips, profile).lines.map {
        Triple(it.lumber.stock, it.minWidth, it.minLength)
      },
    )
  }

  @Test
  fun aPartWiderThan12InchesHasNoWidth() {
    val wide =
      listOf(
        flat(0, inch(12) + Length(1), inch(0, 3, 4), inch(20)),
        flat(1, inch(12), inch(0, 3, 4), inch(20), MAPLE),
      )
    val (walnut, maple) = shoppingFor(wide, profile).lines
    assertNull(walnut.minWidth)
    assertEquals(inch(20), walnut.minLength)
    assertEquals(inch(12, 1, 4), maple.minWidth)
  }

  @Test
  fun nothingToBuy() {
    assertEquals(Shopping(emptyList(), 0.0), shoppingFor(emptyList(), profile))
  }

  /**
   * 1-33/64" and a quarter for its edges is over 1-3/4", so a board of 2" is the next to ask for.
   */
  @Test
  fun theSmallestBoardIsSaidInQuartersRoundedUp() {
    val strip = flat(0, inch(1, 33, 64), inch(1), inch(22, 5, 8))
    val line = shoppingFor(listOf(strip), profile).lines.single()
    assertEquals(inch(1, 49, 64) to inch(22, 5, 8), line.minWidth to line.minLength)
    assertEquals("Boards at least 2\" wide and 22-3/4\" long", line.boardText(Examples.fmt))
    assertEquals(
      "Glue up from narrower boards, at least 22-3/4\" long",
      line.copy(minWidth = null).boardText(Examples.fmt),
    )
  }
}
