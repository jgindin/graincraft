package com.jaygindin.graincraft.core.geometry

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A point or vector in the plane, in nanometres. */
data class Vec2(val x: Double, val y: Double)

/** An axis-aligned box, in nanometres. */
data class Rect2(val x0: Double, val y0: Double, val x1: Double, val y1: Double)

/** The side of a line a polygon is clipped to: keeps the points with `normal·p ≤ offset`. */
data class HalfPlane(val normal: Vec2, val offset: Double)

/**
 * A 2D affine transform: x' = a·x + b·y + tx, y' = c·x + d·y + ty.
 *
 * Doubles are used because recipes rotate by arbitrary angles; quarter turns and mirrors are built
 * with exact 0 and ±1 entries so axis-aligned pieces stay exactly on the nanometre grid.
 */
data class Affine2(
  val a: Double,
  val b: Double,
  val c: Double,
  val d: Double,
  val tx: Double,
  val ty: Double,
) {
  /** This transform applied after [other]. */
  operator fun times(other: Affine2): Affine2 =
    Affine2(
      a = a * other.a + b * other.c,
      b = a * other.b + b * other.d,
      c = c * other.a + d * other.c,
      d = c * other.b + d * other.d,
      tx = a * other.tx + b * other.ty + tx,
      ty = c * other.tx + d * other.ty + ty,
    )

  fun apply(p: Vec2): Vec2 = Vec2(a * p.x + b * p.y + tx, c * p.x + d * p.y + ty)

  private val determinant: Double
    get() = a * d - b * c

  fun inverse(): Affine2 {
    val det = determinant
    require(det != 0.0) { "A transform with no area cannot be inverted" }
    val ia = d / det
    val ib = -b / det
    val ic = -c / det
    val id = a / det
    return Affine2(ia, ib, ic, id, -(ia * tx + ib * ty), -(ic * tx + id * ty))
  }

  /** True when the transform reverses orientation (determinant < 0). */
  val mirrored: Boolean
    get() = determinant < 0.0

  /** True when a, b, c, d are each 0 or ±1 (quarter turns and mirrors). */
  val axisAligned: Boolean
    get() = listOf(a, b, c, d).all { it == 0.0 || abs(it) == 1.0 }

  companion object {
    val IDENTITY = Affine2(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)

    fun translate(dx: Double, dy: Double) = Affine2(1.0, 0.0, 0.0, 1.0, dx, dy)

    fun rotate(radians: Double): Affine2 {
      val cs = cos(radians)
      val sn = sin(radians)
      return Affine2(cs, -sn, sn, cs, 0.0, 0.0)
    }

    /** Counter-clockwise quarter turns, with exact 0 and ±1 entries; [n] may be negative. */
    fun rotateQuarterTurns(n: Int): Affine2 =
      when (((n % QUARTERS) + QUARTERS) % QUARTERS) {
        0 -> IDENTITY
        1 -> Affine2(0.0, -1.0, 1.0, 0.0, 0.0, 0.0)
        2 -> Affine2(-1.0, 0.0, 0.0, -1.0, 0.0, 0.0)
        else -> Affine2(0.0, 1.0, -1.0, 0.0, 0.0, 0.0)
      }

    /** y → −y. */
    fun mirrorY() = Affine2(1.0, 0.0, 0.0, -1.0, 0.0, 0.0)

    /** (x, y) → (y, x). */
    fun swapXY() = Affine2(0.0, 1.0, 1.0, 0.0, 0.0, 0.0)

    private const val QUARTERS = 4
  }
}
