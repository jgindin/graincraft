package com.jaygindin.graincraft.core.geometry

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A convex polygon with its points in counter-clockwise order, in nanometres. */
data class Polygon(val points: List<Vec2>) {
  /** The shoelace area; positive because the points run counter-clockwise. */
  fun area(): Double {
    var sum = 0.0
    for (i in points.indices) {
      val p = points[i]
      val q = points[(i + 1) % points.size]
      sum += p.x * q.y - q.x * p.y
    }
    return sum / 2
  }

  /**
   * Sutherland–Hodgman against one half-plane. Null when no area is left, so a piece that is only
   * touched along an edge or at a corner counts as gone.
   */
  fun clip(h: HalfPlane): Polygon? {
    val tolerance = TOLERANCE * hypot(h.normal.x, h.normal.y)
    val out = ArrayList<Vec2>()
    for (i in points.indices) {
      val cur = points[i]
      val next = points[(i + 1) % points.size]
      val dCur = h.normal.x * cur.x + h.normal.y * cur.y - h.offset
      val dNext = h.normal.x * next.x + h.normal.y * next.y - h.offset
      // A vertex within the tolerance of the line is on it: kept, never a crossing. A crossing
      // exists only when the two vertices are strictly on opposite sides beyond the tolerance.
      if (dCur <= tolerance) addDistinct(out, cur)
      val crosses =
        (dCur < -tolerance && dNext > tolerance) || (dCur > tolerance && dNext < -tolerance)
      if (crosses) {
        val t = (dCur / (dCur - dNext)).coerceIn(0.0, 1.0)
        addDistinct(out, Vec2(cur.x + t * (next.x - cur.x), cur.y + t * (next.y - cur.y)))
      }
    }
    if (out.size > 1 && near(out.first(), out.last())) out.removeAt(out.lastIndex)
    if (out.size < MIN_POINTS) return null
    val result = Polygon(out)
    return if (result.area() > MIN_AREA) result else null
  }

  /** Applies [t], reversing the points when it mirrors so they stay counter-clockwise. */
  fun transformed(t: Affine2): Polygon {
    val moved = points.map { t.apply(it) }
    return Polygon(if (t.mirrored) moved.asReversed() else moved)
  }

  /** The overlap with [other], found by clipping this polygon by each edge of the other. */
  fun intersectionArea(other: Polygon): Double {
    var current: Polygon = this
    for (i in other.points.indices) {
      val p = other.points[i]
      val q = other.points[(i + 1) % other.points.size]
      // For a counter-clockwise edge the interior is on the left, so the outward normal is the
      // edge direction turned a quarter clockwise.
      val normal = Vec2(q.y - p.y, p.x - q.x)
      val clipped = current.clip(HalfPlane(normal, normal.x * p.x + normal.y * p.y)) ?: return 0.0
      current = clipped
    }
    return current.area()
  }

  /**
   * The narrowest the polygon is across, the least of its heights over each of its edges: a convex
   * polygon is narrowest perpendicular to one of them.
   */
  fun minWidth(): Double =
    points.indices.minOfOrNull { i ->
      val p = points[i]
      val q = points[(i + 1) % points.size]
      val length = hypot(q.x - p.x, q.y - p.y)
      points.maxOf { r -> abs((q.x - p.x) * (r.y - p.y) - (q.y - p.y) * (r.x - p.x)) } / length
    } ?: 0.0

  fun bounds(): Rect2 {
    var x0 = Double.POSITIVE_INFINITY
    var y0 = Double.POSITIVE_INFINITY
    var x1 = Double.NEGATIVE_INFINITY
    var y1 = Double.NEGATIVE_INFINITY
    for (p in points) {
      x0 = min(x0, p.x)
      y0 = min(y0, p.y)
      x1 = max(x1, p.x)
      y1 = max(y1, p.y)
    }
    return Rect2(x0, y0, x1, y1)
  }

  private fun addDistinct(out: MutableList<Vec2>, p: Vec2) {
    if (out.isEmpty() || !near(out.last(), p)) out.add(p)
  }

  private fun near(a: Vec2, b: Vec2) = abs(a.x - b.x) <= TOLERANCE && abs(a.y - b.y) <= TOLERANCE

  companion object {
    /** A millionth of a nanometre: far below any real cut, above double rounding at board size. */
    private const val TOLERANCE = 1e-6
    private const val MIN_POINTS = 3
    private const val MIN_AREA = 1e-6

    fun rect(x0: Double, y0: Double, x1: Double, y1: Double) =
      Polygon(listOf(Vec2(x0, y0), Vec2(x1, y0), Vec2(x1, y1), Vec2(x0, y1)))
  }
}
