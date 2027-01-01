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
    for (design in PlanExamples.buildable) {
      val parts = compiled(design).cutList
      bevelled += parts.count { it.bevel != null }
      assertEquals(parts, partsOf(stripsOf(parts), profile), design.pattern.toString())
    }
    assertTrue(bevelled > 0, "no bevelled blank was covered")
  }

  @Test
  fun thereIsOneStripForEveryCopyNumberedInOrder() {
    val parts = compiled(PlanExamples.buildable.first()).cutList
    val strips = stripsOf(parts)
    assertEquals(parts.sumOf { it.count }, strips.size)
    assertEquals(List(strips.size) { it }, strips.map { it.id })
  }

  @Test
  fun stripsAreLetteredPastZ() {
    val letters =
      mapOf(0 to "A", 1 to "B", 25 to "Z", 26 to "AA", 27 to "AB", 51 to "AZ", 52 to "BA")
    assertEquals(letters, letters.mapValues { (id, _) -> stripLetters(id) })
    assertEquals(listOf("ZZ", "AAA"), listOf(701, 702).map(::stripLetters))
    assertEquals(1000, List(1000, ::stripLetters).toSet().size)
  }
}
