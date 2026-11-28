package com.jaygindin.graincraft.core.palette

import com.jaygindin.graincraft.core.wood.Rgb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LabTest {
  private fun assertNear(expected: Double, actual: Double, tolerance: Double = 0.5) =
    assertTrue(kotlin.math.abs(expected - actual) <= tolerance, "expected $expected, got $actual")

  @Test
  fun whiteIsOneHundred() {
    val lab = Rgb.hex("#FFFFFF").toLab()
    assertNear(100.0, lab.l)
    assertNear(0.0, lab.chroma)
  }

  @Test
  fun blackIsZero() {
    val lab = Rgb.hex("#000000").toLab()
    assertNear(0.0, lab.l)
    assertNear(0.0, lab.chroma)
  }

  @Test
  fun midGreyIsAboutFifty() {
    val lab = Rgb.hex("#777777").toLab()
    assertNear(50.0, lab.l)
    assertNear(0.0, lab.a)
    assertNear(0.0, lab.b)
  }

  // Reference: a standard sRGB (D65, 2 degree observer) to CIELAB conversion of #8B5A2B gives
  // L* 42.73, a* 15.49, b* 34.70.
  @Test
  fun saddleBrownMatchesReference() {
    val lab = Rgb.hex("#8B5A2B").toLab()
    assertNear(42.73, lab.l)
    assertNear(15.49, lab.a)
    assertNear(34.70, lab.b)
    assertNear(38.0, lab.chroma)
    assertNear(66.0, lab.hueDegrees, 1.0)
  }

  @Test
  fun hueIsInZeroToThreeSixty() {
    for (hex in listOf("#0000FF", "#FF0000", "#00FF00", "#6A0DAD", "#777777")) {
      val h = Rgb.hex(hex).toLab().hueDegrees
      assertTrue(h >= 0.0 && h < 360.0, "$hex hue $h")
    }
    assertEquals(0.0, Lab(50.0, 0.0, 0.0).hueDegrees)
  }

  @Test
  fun extremesAreFinite() {
    for (argb in
      listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF000001.toInt(), 0xFF010000.toInt())) {
      val lab = Rgb(argb).toLab()
      assertTrue(lab.l.isFinite() && lab.a.isFinite() && lab.b.isFinite())
      assertTrue(lab.chroma.isFinite() && lab.hueDegrees.isFinite())
    }
  }
}
