package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals

/** Whether a stripe period builds at an angle in a shop: bounds, and rows the saw can cut. */
class ChevronStripsBuildTest {
  private fun strips(count: Int, width: Length) = List(count) { Strip("hard-maple", width) }

  private val shop = ShopProfile()

  @Test
  fun rowsDeeperThanTheSawFailAtShallowAngles() {
    // A 2" period: the row is 2" at 45°, 3.46" at 30° (over the 3" saw) and 1.15" at 60°.
    val period = strips(2, Length.inches(1))
    assertEquals(true, chevronStripsBuild(period, 45, shop))
    assertEquals(false, chevronStripsBuild(period, 30, shop))
    assertEquals(true, chevronStripsBuild(period, 60, shop))
  }

  @Test
  fun countAndWidthBoundsStillApply() {
    assertEquals(false, chevronStripsBuild(strips(1, Length.inches(1)), 45, shop))
    assertEquals(false, chevronStripsBuild(strips(9, Length.inches(0, 1, 4)), 45, shop))
    assertEquals(false, chevronStripsBuild(strips(2, Length.inches(0, 1, 16)), 45, shop))
  }
}
