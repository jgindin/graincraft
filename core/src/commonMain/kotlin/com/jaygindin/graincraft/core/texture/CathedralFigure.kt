package com.jaygindin.graincraft.core.texture

import com.jaygindin.graincraft.core.layout.FaceFrame
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.sqrt

/**
 * The growth rings that a face-grain part's face cuts, in texture inches: across the strip (as the
 * texture's y) and along its length (as its x). The rings are cylinders about a pith that runs
 * along the strip on its heart side, 3" to 8" beyond the strip's face and up to half the strip's
 * width off its centre, tapering slightly along the length. The face is a plane at the part's depth
 * in the strip, so where it passes straight over the pith it meets each ring at a shallow angle and
 * the rings spread into a cathedral's arches; towards the edges they bunch into near-straight
 * lines, as on a flat-sawn board.
 *
 * Everything but the depth and the heart side comes from [seed], so the faces of one strip (a
 * bookmatch's two halves) cut the same rings at their own depths.
 */
internal class CathedralFigure(face: FaceFrame, seed: Int, acrossIn: Double) {
  /** Where the pith lies across the texture, in inches from its edge. */
  val pithAcross: Double

  /** From the face's plane to the pith, in inches. */
  private val pithDepth: Double

  /** Rings per inch of radius. */
  val ringsPerInch: Double
  private val taper: Double

  init {
    val stripWidth = face.stripWidth / Length.NM_PER_INCH
    val stripHeight = face.stripHeight / Length.NM_PER_INCH
    val depth = face.depth / Length.NM_PER_INCH
    val beyond = PITH_MIN_BEYOND + unit(seed, SALT_BEYOND) * PITH_BEYOND_SPAN
    pithAcross = acrossIn / 2 + (2 * unit(seed, SALT_OFFSET) - 1) * stripWidth / 2
    pithDepth = if (face.heartUp) stripHeight + beyond - depth else depth + beyond
    ringsPerInch = MIN_RINGS_PER_INCH + unit(seed, SALT_RINGS) * RINGS_PER_INCH_SPAN
    val sign = if (unit(seed, SALT_TAPER_SIGN) < HALF) -1 else 1
    taper = sign * (MIN_TAPER + unit(seed, SALT_TAPER) * TAPER_SPAN)
  }

  /** The ring number at a point of the face: whole numbers are the rings' outer edges. */
  fun ring(acrossIn: Double, alongIn: Double): Double {
    val dx = acrossIn - pithAcross
    return (sqrt(dx * dx + pithDepth * pithDepth) - taper * alongIn) * ringsPerInch
  }

  private companion object {
    // The pith's distance beyond the strip's heart-side face, in inches.
    const val PITH_MIN_BEYOND = 3.0
    const val PITH_BEYOND_SPAN = 5.0

    // Rings per inch of radius, and how fast the rings close in along the length (inches of
    // radius per inch of length).
    const val MIN_RINGS_PER_INCH = 6.0
    const val RINGS_PER_INCH_SPAN = 4.0
    const val MIN_TAPER = 0.035
    const val TAPER_SPAN = 0.03

    const val HALF = 0.5
    const val SALT_BEYOND = 0x1b873593
    const val SALT_OFFSET = 0x2c1b3c6d
    const val SALT_RINGS = 0x297a2d39
    const val SALT_TAPER = 0x3c6ef372
    const val SALT_TAPER_SIGN = 0x0a54ff53
    const val UNIT_DROP = 8
    const val UNIT_RANGE = 16777216.0

    /** A value in 0..1 from [seed], one per [salt]. */
    fun unit(seed: Int, salt: Int): Double = (mix(seed xor salt) ushr UNIT_DROP) / UNIT_RANGE
  }
}
