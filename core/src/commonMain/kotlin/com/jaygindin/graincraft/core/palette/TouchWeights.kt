package com.jaygindin.graincraft.core.palette

import com.jaygindin.graincraft.core.layout.BoardLayout
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * How much boundary each pair of different wood roles shares on the board, as a share of all such
 * boundary (the shares sum to 1). Keys are `(smaller role, larger role)`. Pieces tile the board, so
 * two pieces touch exactly where an edge of one overlaps a collinear edge of the other; seams
 * between pieces of one role are not counted. Edges count as collinear when they are within the
 * engine's 1 micrometre tolerance, since pieces snap their own vertices.
 */
fun touchWeights(layout: BoardLayout): Map<Pair<Int, Int>, Double> {
  val edges = ArrayList<Edge>()
  for (piece in layout.pieces) {
    val pts = piece.polygon
    for (i in pts.indices) {
      val p = pts[i]
      val q = pts[(i + 1) % pts.size]
      Edge.of(p.x.nanometres, p.y.nanometres, q.x.nanometres, q.y.nanometres, piece.woodRole)
        ?.let(edges::add)
    }
  }
  val lengths = HashMap<Pair<Int, Int>, Double>()
  for (line in collinearGroups(edges)) sweep(line, lengths)
  val total = lengths.values.sum()
  if (total <= 0.0) return emptyMap()
  return lengths.mapValues { it.value / total }
}

/** The engine's length tolerance, in nanometres: 1 micrometre. */
private const val TOLERANCE_NM = 1000.0

/** Edges whose directions differ by less than this many radians may lie on one line. */
private const val ANGLE_TOLERANCE = 1e-5

/** An edge, with its direction as an angle in `[-tolerance, pi - tolerance)`. */
private class Edge(
  val angle: Double,
  val x0: Double,
  val y0: Double,
  val x1: Double,
  val y1: Double,
  val role: Int,
) {
  companion object {
    fun of(px: Long, py: Long, qx: Long, qy: Long, role: Int): Edge? {
      if (px == qx && py == qy) return null
      var angle = atan2((qy - py).toDouble(), (qx - px).toDouble())
      if (angle < 0.0) angle += PI
      if (angle >= PI) angle -= PI
      if (angle > PI - ANGLE_TOLERANCE) angle -= PI
      return Edge(angle, px.toDouble(), py.toDouble(), qx.toDouble(), qy.toDouble(), role)
    }
  }
}

/** Edges on one line, as intervals along a shared unit direction. */
private class Line(val spans: List<Span>)

private class Span(val start: Double, val end: Double, val role: Int)

/** Groups edges by direction within [ANGLE_TOLERANCE], then by distance from the origin. */
private fun collinearGroups(edges: List<Edge>): List<Line> {
  val lines = ArrayList<Line>()
  for (sameDirection in chains(edges.sortedBy { it.angle }, { it.angle }, ANGLE_TOLERANCE)) {
    val dir = sameDirection.first().angle
    val ux = cos(dir)
    val uy = sin(dir)
    val offset = { e: Edge -> ux * (e.y0 + e.y1) / 2 - uy * (e.x0 + e.x1) / 2 }
    for (line in chains(sameDirection.sortedBy(offset), offset, TOLERANCE_NM)) {
      val spans = line.map {
        val a = ux * it.x0 + uy * it.y0
        val b = ux * it.x1 + uy * it.y1
        Span(minOf(a, b), maxOf(a, b), it.role)
      }
      lines.add(Line(spans))
    }
  }
  return lines
}

/** Splits [sorted] wherever [key] jumps by more than [gap] between neighbours. */
private fun <T> chains(sorted: List<T>, key: (T) -> Double, gap: Double): List<List<T>> {
  val out = ArrayList<MutableList<T>>()
  for (item in sorted) {
    val last = out.lastOrNull()
    if (last != null && key(item) - key(last.last()) <= gap) last.add(item)
    else out.add(mutableListOf(item))
  }
  return out
}

/** Adds the overlap of spans of different roles on one line to [lengths]. */
private fun sweep(line: Line, lengths: MutableMap<Pair<Int, Int>, Double>) {
  val active = ArrayList<Span>()
  for (s in line.spans.sortedWith(compareBy<Span> { it.start }.thenBy { it.end })) {
    active.removeAll { it.end <= s.start }
    for (other in active.filter { it.role != s.role }) {
      val overlap = minOf(other.end, s.end) - s.start
      val pair = minOf(other.role, s.role) to maxOf(other.role, s.role)
      if (overlap > TOLERANCE_NM) lengths[pair] = (lengths[pair] ?: 0.0) + overlap
    }
    active.add(s)
  }
}
