package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CutListPlanTest {
  private val parts = compiled(Examples.a).cutList

  @Test
  fun whatNoPieceGivesIsToBuy() {
    val profile = ShopProfile(roughEdgeAllowance = Length.inches(4))

    val planned = planCutList(parts, listOf(PlanExamples.wal14), profile)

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

    assertTrue(planCutList(parts, plenty, ShopProfile()).shopping.nothingToBuy)
  }
}
