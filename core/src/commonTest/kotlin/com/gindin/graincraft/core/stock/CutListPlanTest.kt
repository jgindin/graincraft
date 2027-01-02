package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CutListPlanTest {
  private val parts = compiled(Examples.a).cutList

  @Test
  fun whatNoPieceGivesIsToBuy() {
    val profile = ShopProfile(roughEdgeAllowance = Length.inches(4))

    val planned = planStrips(stripsOf(parts), listOf(PlanExamples.wal14), profile)

    assertEquals(planLumber(stripsOf(parts), listOf(PlanExamples.wal14), profile), planned.plan)
    assertTrue(planned.plan.pieces.isNotEmpty())
    assertEquals(shoppingFor(planned.plan.unplaced, profile), planned.shopping)
    assertFalse(planned.shopping.nothingToBuy)
  }

  @Test
  fun piecesForEveryStripLeaveNothingToBuy() {
    val plenty =
      listOf("black-walnut", "hard-maple").mapIndexed { i, wood ->
        val size =
          PlanExamples.surfaced(Length.inches(1, 3, 4), Length.inches(8), Length.inches(60))
        PlanExamples.piece("p$i", PieceLabel("ANY", listOf(i + 1)), wood, size)
      }

    assertTrue(planStrips(stripsOf(parts), plenty, ShopProfile()).shopping.nothingToBuy)
  }

  /** The quick plan is short of a strip that the longer search finds a place for. */
  @Test
  fun aQuickPlanSaysWhetherLookingLongerMayPlaceMore() {
    val real = RealDesigns.all.single { it.name == "end pixel initials" }
    val parts = assertIs<CompileResult.Ok>(real.compile()).compiled.cutList
    val pieces = RealRacks.of(stripsOf(parts), real.shop).getValue("enough")

    val quick = planStripsQuickly(stripsOf(parts), pieces, real.shop)
    val longer = planStrips(stripsOf(parts), pieces, real.shop)

    assertFalse(quick.shopping.nothingToBuy)
    assertFalse(quick.isSettled)
    assertTrue(longer.shopping.nothingToBuy)
    assertTrue(longer.isSettled)
  }

  @Test
  fun aQuickPlanThatIsTheBestIsSettledEvenWhenShort() {
    val real = RealDesigns.all.single { it.name == "edge stripes 18x12" }
    val parts = assertIs<CompileResult.Ok>(real.compile()).compiled.cutList
    val pieces = RealRacks.of(stripsOf(parts), real.shop).getValue("short")

    val quick = planStripsQuickly(stripsOf(parts), pieces, real.shop)

    assertFalse(quick.shopping.nothingToBuy)
    assertTrue(quick.isBest && quick.isSettled)
    assertEquals(planStrips(stripsOf(parts), pieces, real.shop), quick)
  }
}
