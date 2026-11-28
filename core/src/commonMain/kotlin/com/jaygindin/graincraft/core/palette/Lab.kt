package com.jaygindin.graincraft.core.palette

import com.jaygindin.graincraft.core.wood.Rgb
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * A colour in CIELAB (D65): lightness [l] from 0 to 100, and the green-red [a] and blue-yellow [b]
 * axes.
 */
data class Lab(val l: Double, val a: Double, val b: Double) {
  /** How saturated the colour is: `C*`. */
  val chroma: Double
    get() = sqrt(a * a + b * b)

  /** The hue angle `h` in degrees, from 0 up to but excluding 360; 0 for a colour with no hue. */
  val hueDegrees: Double
    get() {
      if (chroma < NO_HUE_CHROMA) return 0.0
      val degrees = atan2(b, a) * DEGREES_PER_HALF_TURN / PI
      return if (degrees < 0.0) degrees + FULL_TURN else degrees
    }
}

/** This sRGB colour in CIELAB under the D65 white point. */
fun Rgb.toLab(): Lab {
  val r = linearChannel((argb shr RED_SHIFT) and CHANNEL_MASK)
  val g = linearChannel((argb shr GREEN_SHIFT) and CHANNEL_MASK)
  val bl = linearChannel(argb and CHANNEL_MASK)
  val x = XR * r + XG * g + XB * bl
  val y = YR * r + YG * g + YB * bl
  val z = ZR * r + ZG * g + ZB * bl
  val fx = labF(x / WHITE_X)
  val fy = labF(y)
  val fz = labF(z / WHITE_Z)
  return Lab(l = L_SCALE * fy - L_OFFSET, a = A_SCALE * (fx - fy), b = B_SCALE * (fy - fz))
}

private fun linearChannel(channel: Int): Double {
  val c = channel / CHANNEL_MASK.toDouble()
  return if (c <= SRGB_KNEE) c / SRGB_LOW_DIVISOR
  else ((c + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_GAMMA)
}

private fun labF(t: Double): Double =
  if (t > EPSILON) t.pow(1.0 / 3.0) else (KAPPA * t + L_OFFSET) / L_SCALE

private const val PI = kotlin.math.PI
private const val DEGREES_PER_HALF_TURN = 180.0
private const val FULL_TURN = 360.0
private const val NO_HUE_CHROMA = 1e-9
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val CHANNEL_MASK = 0xFF
private const val SRGB_KNEE = 0.04045
private const val SRGB_LOW_DIVISOR = 12.92
private const val SRGB_OFFSET = 0.055
private const val SRGB_SCALE = 1.055
private const val SRGB_GAMMA = 2.4

// The sRGB to XYZ matrix (D65) and the D65 reference white, Y = 1.
private const val XR = 0.4124564
private const val XG = 0.3575761
private const val XB = 0.1804375
private const val YR = 0.2126729
private const val YG = 0.7151522
private const val YB = 0.0721750
private const val ZR = 0.0193339
private const val ZG = 0.1191920
private const val ZB = 0.9503041
private const val WHITE_X = 0.95047
private const val WHITE_Z = 1.08883

// CIE constants: epsilon = (6/29)^3 and kappa = (29/3)^3.
private const val EPSILON = 216.0 / 24389.0
private const val KAPPA = 24389.0 / 27.0
private const val L_SCALE = 116.0
private const val L_OFFSET = 16.0
private const val A_SCALE = 500.0
private const val B_SCALE = 200.0
