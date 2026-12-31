package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StripNeedTest {
  private val profile = ShopProfile()

  @Test
  fun partsSurviveTheRoundTrip() {
    var bevelled = 0
    for (design in PlanExamples.designs) {
      val parts = compiledOrNull(design)?.cutList ?: continue
      bevelled += parts.count { it.bevel != null }
      assertEquals(parts, partsOf(stripsOf(parts), profile), design.pattern.toString())
    }
    assertTrue(bevelled > 0, "no bevelled blank was covered")
  }

  @Test
  fun thereIsOneStripForEveryCopyNumberedInOrder() {
    val parts = compiledOrNull(PlanExamples.designs.first())!!.cutList
    val strips = stripsOf(parts)
    assertEquals(parts.sumOf { it.count }, strips.size)
    assertEquals(List(strips.size) { it }, strips.map { it.id })
  }
}
