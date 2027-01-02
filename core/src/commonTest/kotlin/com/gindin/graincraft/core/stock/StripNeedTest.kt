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

  /** M is the brick pattern's mortar panel, and I and O read as 1 and 0. */
  @Test
  fun lettersThatCouldBeTakenForSomethingElseAreSkipped() {
    assertEquals("ABCDEFGHJKLNPQRSTUVWXYZ", List(23, ::stripLetters).joinToString(""))
    assertTrue(List(1000, ::stripLetters).none { letters -> letters.any { it in "IMO" } })
  }

  @Test
  fun stripsAreLetteredPastZ() {
    val letters =
      mapOf(0 to "A", 1 to "B", 22 to "Z", 23 to "AA", 24 to "AB", 45 to "AZ", 46 to "BA")
    assertEquals(letters, letters.mapValues { (id, _) -> stripLetters(id) })
    assertEquals(listOf("ZZ", "AAA"), listOf(551, 552).map(::stripLetters))
    assertEquals(1000, List(1000, ::stripLetters).toSet().size)
  }

  /** Only a damaged file has one below zero, and it must not keep the whole lumber list shut. */
  @Test
  fun everyNumberHasLettersOfItsOwn() {
    assertEquals(listOf("-A", "-B", "-AA"), listOf(-1, -2, -24).map(::stripLetters))
    val ids =
      (-600..600) + listOf(Int.MIN_VALUE, Int.MIN_VALUE + 1, Int.MAX_VALUE - 1, Int.MAX_VALUE)
    assertEquals(ids.size, ids.map(::stripLetters).toSet().size)
  }
}
