package com.gindin.graincraft.core.stock

import kotlin.test.Test
import kotlin.test.assertEquals

/** The plans of [SLOW_CASES], which [RealDesignsTest] leaves out. */
class SlowPlansTest {
  @Test
  fun plansAreAsGoodAsRecorded() {
    val slow = REAL_CASES.filter { "$it" in SLOW_CASES }
    assertEquals(SLOW_CASES, slow.map { "$it" }.toSet())
    assertEquals(emptyList(), changesIn(slow.associateWith(::planned)), "see RecordedPlans.kt")
  }
}
