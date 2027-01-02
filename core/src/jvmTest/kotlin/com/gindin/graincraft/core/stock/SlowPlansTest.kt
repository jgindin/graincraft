package com.gindin.graincraft.core.stock

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** The plans of [SLOW_CASES], which [RealDesignsTest] leaves out. */
class SlowPlansTest {
  @Test
  fun plansAreAsGoodAsRecorded() {
    val slow = REAL_CASES.filter { "$it" in SLOW_CASES }
    assertEquals(SLOW_CASES, slow.map { "$it" }.toSet())
    assertEquals(emptyList(), changesIn(slow.associateWith(::planned)), "see RecordedPlans.kt")
  }

  /**
   * [RealDesignsTest] has the same for the quick search. These are boards whose plan the longer one
   * changes, so what it does with several pieces at once is compared too.
   */
  @Test
  fun theLongerSearchDoesNotDependOnTheOrderEither() {
    val random = Random(1)
    for (name in listOf("edge 16 widths of walnut, mixed", "end pixel initials, short")) {
      val case = REAL_CASES.single { "$it" == name }
      val found = planned(case).plan
      val quick = searchLumber(case.strips, case.pieces, case.shop, QUICK).plan
      assertNotEquals(quick.pieces, found.pieces, "the longer search found nothing for $name")
      val strips = case.strips.shuffled(random)
      val again = searchLumber(strips, case.pieces.shuffled(random), case.shop).plan
      assertEquals(found.pieces, again.pieces, name)
      assertEquals(found.unplaced, again.unplaced, name)
    }
  }
}
