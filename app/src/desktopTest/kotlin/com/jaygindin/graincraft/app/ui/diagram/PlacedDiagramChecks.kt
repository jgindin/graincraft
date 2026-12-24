package com.jaygindin.graincraft.app.ui.diagram

import com.jaygindin.graincraft.core.guide.DiagramElement
import com.jaygindin.graincraft.core.guide.PlacedDiagram
import com.jaygindin.graincraft.core.guide.PlacedLabel
import kotlin.test.assertFalse

private const val SLACK = 1e-6

/** An element's box as x, y, w, h; a note has none. */
private fun extent(e: DiagramElement): List<Double>? {
  val points =
    when (e) {
      is DiagramElement.Box -> listOf(e.x to e.y, e.x + e.w to e.y + e.h)
      is DiagramElement.Polygon -> e.points
      is DiagramElement.Dimension -> listOf(e.x1 to e.y1, e.x2 to e.y2)
      is DiagramElement.Line -> listOf(e.x1 to e.y1, e.x2 to e.y2)
      is DiagramElement.Arc -> listOf(e.x to e.y, e.x + e.w to e.y + e.h)
      is DiagramElement.Text -> return null
    }
  val x = points.minOf { it.first }
  val y = points.minOf { it.second }
  return listOf(x, y, points.maxOf { it.first } - x, points.maxOf { it.second } - y)
}

private fun overlaps(a: List<Double>, b: List<Double>) =
  a[0] < b[0] + b[2] - SLACK &&
    b[0] < a[0] + a[2] - SLACK &&
    a[1] < b[1] + b[3] - SLACK &&
    b[1] < a[1] + a[3] - SLACK

/** Whether the segment from [p] to [q] passes through the inside of [box]. */
private fun crosses(p: Pair<Double, Double>, q: Pair<Double, Double>, box: List<Double>): Boolean {
  var enter = 0.0
  var leave = 1.0
  val dx = q.first - p.first
  val dy = q.second - p.second
  val sides =
    listOf(
      -dx to p.first - box[0] - SLACK,
      dx to box[0] + box[2] - SLACK - p.first,
      -dy to p.second - box[1] - SLACK,
      dy to box[1] + box[3] - SLACK - p.second,
    )
  for ((d, room) in sides) {
    when {
      d == 0.0 -> if (room < 0) return false
      d < 0 -> enter = maxOf(enter, room / d)
      else -> leave = minOf(leave, room / d)
    }
  }
  return enter < leave
}

private fun isFilled(e: DiagramElement) =
  (e is DiagramElement.Box && e.fill != null) || (e is DiagramElement.Polygon && e.fill != null)

private fun PlacedLabel.box() = listOf(x, y, width, height)

/** The room [e] keeps clear of other labels: a dimension's ticks reach [tick] past its line. */
private fun keepClear(e: DiagramElement, tick: Double): List<Double>? {
  val extent = extent(e) ?: return null
  return when {
    isFilled(e) || e is DiagramElement.Line -> extent
    e is DiagramElement.Dimension ->
      listOf(extent[0] - tick, extent[1] - tick, extent[2] + 2 * tick, extent[3] + 2 * tick)
    else -> null
  }
}

/** [label] is clear of every shape but its own, and its leader crosses no piece but its own. */
private fun assertClearOfShapes(
  what: String,
  label: PlacedLabel,
  shapes: List<DiagramElement>,
  tick: Double,
) {
  for ((j, e) in shapes.withIndex()) {
    val keep = keepClear(e, tick)
    if (j == label.owner || keep == null) continue
    assertFalse(overlaps(label.box(), keep), "$what: '${label.text}' on $e")
    val crossed =
      isFilled(e) && label.leader.orEmpty().zipWithNext().any { (p, q) -> crosses(p, q, keep) }
    assertFalse(crossed, "$what: the leader of '${label.text}' crosses $e")
  }
}

/**
 * No label overlaps another, a filled shape, a line or a dimension (with its ticks) but its own;
 * and no leader crosses a filled shape but its own.
 */
internal fun assertClear(what: String, placed: PlacedDiagram, tick: Double) {
  for ((i, a) in placed.labels.withIndex()) {
    for (b in placed.labels.drop(i + 1)) {
      assertFalse(overlaps(a.box(), b.box()), "$what: '${a.text}' on '${b.text}'")
    }
    assertClearOfShapes(what, a, placed.shapes, tick)
  }
}
