package com.jaygindin.graincraft.core.guide

/** Four corners, each sharing an x and a y with its neighbours, make an axis-aligned rectangle. */
private const val RECTANGLE_CORNERS = 4

/**
 * The staircase from above as glued, its first row at the bottom, coloured by species, with the
 * shift between the first two rows measured. `lines` (in the staircase's inches) are drawn dashed:
 * the rip's cuts, when the drawing is for the rip.
 */
internal fun staircaseDiagram(
  g: GuideContext,
  s: Staircase,
  lines: List<Pair<Pair<Double, Double>, Pair<Double, Double>>>,
): Diagram {
  val xs = s.parts.flatMap { p -> p.points.map { it.first } }
  val ys = s.parts.flatMap { p -> p.points.map { it.second } }
  val x0 = xs.min()
  val top = ys.max()
  val height = top - ys.min()
  // The rows rise up the page, so y is measured down from the top row.
  fun at(p: Pair<Double, Double>) = MARGIN + p.first - x0 to MARGIN + top - p.second
  val elements = s.parts.map { shape(g, it, ::at) }.toMutableList()
  for ((a, b) in lines) {
    val (x1, y1) = at(a)
    val (x2, y2) = at(b)
    elements += DiagramElement.Line(x1, y1, x2, y2, dashed = true)
  }
  val below = MARGIN + height + DIMENSION_GAP
  val shift = s.shift.inches
  elements += DiagramElement.Dimension(MARGIN, below, MARGIN + shift, below, g.fp(s.shift))
  val width = xs.max() - x0
  return Diagram(width + 2 * MARGIN, below + DIMENSION_GAP + MARGIN, elements)
}

/**
 * The columns glued up from above, before the ends and sides are trimmed, with the columns that are
 * turned over hatched.
 */
internal fun columnsDiagram(g: GuideContext, c: ColumnGlue): Diagram {
  val xs = c.parts.flatMap { p -> p.points.map { it.first } }
  val ys = c.parts.flatMap { p -> p.points.map { it.second } }
  val x0 = xs.min()
  val y0 = ys.min()
  fun at(p: Pair<Double, Double>) = MARGIN + p.first - x0 to MARGIN + p.second - y0
  val elements = c.parts.map { shape(g, it, ::at) }.toMutableList()
  val length = c.length.inches
  val width = c.width.inches
  val below = MARGIN + width + DIMENSION_GAP
  val right = MARGIN + length + DIMENSION_GAP
  elements += DiagramElement.Dimension(MARGIN, below, MARGIN + length, below, g.f(c.length))
  elements += DiagramElement.Dimension(right, MARGIN, right, MARGIN + width, g.f(c.width))
  var height = below + DIMENSION_GAP
  if (c.turned.any { it }) {
    height += LABEL_HEIGHT
    elements += DiagramElement.Text(MARGIN, height, "Hatched columns are turned over.")
  }
  return Diagram(right + LABEL_HEIGHT * 2 + MARGIN, height + MARGIN, elements)
}

/** A rectangular part is a box; any other shape a polygon. */
private fun shape(
  g: GuideContext,
  part: FacePart,
  at: (Pair<Double, Double>) -> Pair<Double, Double>,
): DiagramElement {
  val points = part.points.map(at)
  val fill = colour(g, part.speciesId)
  val rectangle =
    points.size == RECTANGLE_CORNERS &&
      points.indices.all { i ->
        val p = points[i]
        val q = points[(i + 1) % points.size]
        p.first == q.first || p.second == q.second
      }
  if (!rectangle) return DiagramElement.Polygon(points, fill, null, hatched = part.hatched)
  val x = points.minOf { it.first }
  val y = points.minOf { it.second }
  val w = points.maxOf { it.first } - x
  val h = points.maxOf { it.second } - y
  return DiagramElement.Box(x, y, w, h, fill, null, hatched = part.hatched)
}
