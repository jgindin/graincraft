package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.units.Length
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SplitsTest {
  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  @Test
  fun fittingPanelIsOneGroup() {
    assertEquals(listOf(0..2), splitPanel(List(3) { inch(2) }, inch(12)))
  }

  @Test
  fun nullLimitIsOneGroup() {
    assertEquals(listOf(0..3), splitPanel(List(4) { inch(20) }, null))
  }

  @Test
  fun exampleACheckerboardSplitsInHalf() {
    val widths = listOf(inch(1, 5, 8)) + List(6) { inch(1, 1, 2) } + listOf(inch(1, 5, 8))
    assertEquals(listOf(0..3, 4..7), splitPanel(widths, inch(12)))
  }

  @Test
  fun exampleCBrickTakesLeftmostTie() {
    val widths =
      listOf(3, 0, 3, 0, 3, 0, 3, 0, 3).mapIndexed { i, w ->
        if (i % 2 == 0) inch(w) else inch(0, 1, 4)
      }
    assertEquals(listOf(0..3, 4..8), splitPanel(widths, inch(12)))
  }

  @Test
  fun tenStripsPreferWidestNarrowestThenLeftmost() {
    assertEquals(
      listOf(0..1, 2..3, 4..6, 7..9),
      splitPanel(List(10) { inch(2) }, inch(6)),
    )
  }

  @Test
  fun matchesTryingEverySplit() {
    val random = Random(7)
    repeat(300) {
      val widths = List(random.nextInt(1, 11)) { inch(0, random.nextInt(1, 17), 4) }
      val limit = inch(0, random.nextInt(16, 49), 4)
      assertEquals(everySplit(widths, limit), splitPanel(widths, limit), "$widths under $limit")
    }
  }

  @Test
  fun manyNarrowStripsInManySubPanels() {
    // Five hundred 1/8" strips under a 12" limit: six sub-panels, as even as whole strips make.
    val groups = assertNotNull(splitPanel(List(500) { inch(0, 1, 8) }, inch(12)))
    assertEquals(listOf(83, 83, 83, 83, 84, 84), groups.map { it.count() })
  }

  @Test
  fun zigzagEdgesWidenEveryGroup() {
    // Example D's band: 8 periods of P, the first holding an extra half period of up triangle, and
    // each sub-panel P/2 wider at its zigzag edge. 4 + 4 periods make 5P and 4.5P; 3 + 5 would
    // make 4P and 5.5P, so the split falls between periods 4 and 5.
    val p = Length(43_994_091)
    val widths = listOf(p + p / 2) + List(7) { p }
    assertEquals(listOf(0..3, 4..7), splitPanel(widths, inch(12), edge = p / 2))
    // 6P fits 12" but 6P + P does not, so six equal periods split in half under a P edge.
    assertEquals(listOf(0..5), splitPanel(List(6) { p }, inch(12)))
    assertEquals(listOf(0..2, 3..5), splitPanel(List(6) { p }, inch(12), edge = p))
    // A single period wider than the limit once its edge is added cannot be split.
    assertNull(splitPanel(listOf(inch(11, 3, 4)), inch(12), edge = inch(0, 1, 2)))
  }

  @Test
  fun anEdgeMatchesTryingEverySplitUnderTheLimitLessTheEdge() {
    val random = Random(11)
    repeat(200) {
      val widths = List(random.nextInt(1, 11)) { inch(0, random.nextInt(1, 17), 4) }
      val limit = inch(0, random.nextInt(20, 49), 4)
      val edge = inch(0, random.nextInt(0, 5), 4)
      assertEquals(
        everySplit(widths, limit - edge),
        splitPanel(widths, limit, edge),
        "$widths under $limit with $edge",
      )
    }
  }

  /**
   * The rule as [splitPanel] states it, by trying every split in order of its boundaries: the
   * fewest groups, then the smallest widest, then the widest narrowest, then the first found.
   */
  private fun everySplit(widths: List<Length>, limit: Length): List<IntRange>? {
    if (widths.any { it > limit }) return null
    fun width(r: IntRange) = r.sumOf { widths[it].nanometres }
    fun splits(start: Int): List<List<IntRange>> =
      if (start == widths.size) listOf(emptyList())
      else
        (start until widths.size)
          .takeWhile { end -> width(start..end) <= limit.nanometres }
          .flatMap { end -> splits(end + 1).map { listOf(start..end) + it } }
    return splits(0)
      .minWithOrNull(
        compareBy<List<IntRange>>(
          { it.size },
          { g -> g.maxOf(::width) },
          { g -> -g.minOf(::width) },
        ),
      )
  }

  @Test
  fun tooWideStripIsImpossible() {
    assertNull(splitPanel(listOf(inch(14)), inch(12)))
  }

  @Test
  fun splitEvenlyHalves() {
    assertEquals(listOf(inch(8), inch(8)), splitEvenly(inch(16), inch(12)))
  }

  @Test
  fun splitEvenlyKeepsWholeWhenItFitsOrNoLimit() {
    assertEquals(listOf(inch(10)), splitEvenly(inch(10), inch(12)))
    assertEquals(listOf(inch(30)), splitEvenly(inch(30), null))
  }

  @Test
  fun splitEvenlyPartsSumExactly() {
    val width = Length(25_400_000L * 16 + 1)
    val parts = splitEvenly(width, inch(12))
    assertEquals(2, parts.size)
    assertEquals(width.nanometres, parts.sumOf { it.nanometres })
    assertEquals(parts[0].nanometres, parts[1].nanometres + 1)
  }

  @Test
  fun splitEvenlyIntoCountGivesTheFirstPartsTheExtra() {
    assertEquals(listOf(4L, 3L, 3L), splitEvenly(Length(10), 3).map { it.nanometres })
    assertEquals(listOf(4L, 4L, 3L), splitEvenly(Length(11), 3).map { it.nanometres })
  }

  @Test
  fun subPanelNamesLetterTheParts() {
    assertEquals(listOf("1"), subPanelNames("1", 1))
    assertEquals(listOf("1A", "1B"), subPanelNames("1", 2))
    assertEquals(listOf("MA", "MB"), subPanelNames("M", 2))
  }
}
