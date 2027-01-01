package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals

class StripAmountsTest {
  private fun strips(vararg widths: Int) = widths.mapIndexed { id, width ->
    val inch = Length.inches(1)
    StripNeed(id, "oak", inch * width, inch, inch * 20, PartOrientation.FLAT, listOf("1"))
  }

  /** None, one or two of the first size, and none or one of each other. */
  @Test
  fun amountsMultiplyWithEverySize() {
    assertEquals(3L, amountsOf(strips(1, 1)))
    assertEquals(12L, amountsOf(strips(1, 2, 1, 3)))
  }

  @Test
  fun asManyJoinAsLeaveTheAmountsWithinTheMost() {
    val two = strips(1, 2)
    // 4 amounts, which another 1" strip makes 6, a second 2" one 9 and a 3" one 18.
    val more = strips(1, 2, 3)
    assertEquals(
      listOf(0, 0, 1, 2, 2, 3),
      listOf(4, 5, 6, 9, 17, 18).map { roomFor(more, two, it) },
    )
    assertEquals(3, roomFor(more, emptyList(), 8))
  }
}
