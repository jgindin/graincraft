package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.units.Length

/** How thick the fence is drawn beside a blank, in inches. */
private const val FENCE = 0.25

/**
 * The rows under a bevel blank's table and above its name, in inches: room for a label at the size
 * the app draws it (about 2/3" tall where it fits a narrow pane) between lines, so each label sits
 * beside what it names instead of being pushed away.
 */
private const val ROW = 1.0

/** How far above the fence's top its name's baseline sits, in inches. */
private const val FENCE_NAME_LIFT = 0.1

/** How far above a bevel blank its name is written, so the fence's own label fits under it. */
private const val NAME_ABOVE = 1.5

/** How far apart sub-panels are drawn, so the zigzag between them shows. */
private const val SUB_PANEL_GAP = 0.5

/**
 * The blanks' cross-sections, as they lie on the saw table: a parallelogram blank with its strips
 * filled, its end offcuts outlined and every cut dashed, the cuts' spacing along the face measured;
 * and under it a triangle blank with its two bevels dashed. Either may be missing. The blanks are
 * stacked rather than side by side, so the drawing is no wider than the long blank and stays at a
 * readable scale in a narrow pane.
 */
internal fun bevelRipDiagram(g: GuideContext, flat: BevelBlank?, onEdge: BevelBlank?): Diagram {
  val elements = mutableListOf<DiagramElement>()
  var top = MARGIN + NAME_ABOVE + LABEL_HEIGHT
  var right = MARGIN
  var bottom = top
  if (flat != null) {
    bottom = parallelogramBlank(g, flat, MARGIN, top, elements)
    right = maxOf(right, MARGIN + flat.part.width.inches + FENCE)
    top = bottom + LABEL_HEIGHT * 2
  }
  if (onEdge != null) {
    bottom = triangleBlank(g, onEdge, MARGIN, top, elements)
    right = maxOf(right, MARGIN + onEdge.part.width.inches)
  }
  return Diagram(right + MARGIN, bottom + MARGIN, elements)
}

/**
 * Draws [b] as it lies on the table with its top-left corner at ([x0], [y0]), the fence against its
 * left edge and the table under it: the strips come off the far (right) side of a blade tilted away
 * from the fence, so the first cut takes the offcut off the right end's table face and each later
 * cut lies a fence advance nearer the fence, leaving the remnant against it. Returns the drawing's
 * bottom.
 */
private fun parallelogramBlank(
  g: GuideContext,
  b: BevelBlank,
  x0: Double,
  y0: Double,
  out: MutableList<DiagramElement>,
): Double {
  val width = b.part.width.inches
  val t = b.part.height.inches
  val offcut = b.offcut.inches
  val kerf = b.kerfAlong(g.profile.kerf) / Length.NM_PER_INCH
  val pitch = b.bevel.fenceAdvance.inches
  val strip = pitch - kerf
  val fill = colour(g, b.part.speciesId)
  val table = y0 + t
  out += DiagramElement.Text(x0, y0 - NAME_ABOVE, "${g.name(b.part.speciesId)} blank")
  fenceAndTable(x0, y0, width, t, out)
  // Cut i's centre meets the table at `centre(i)` and leans away from the fence by the offcut at
  // the top face; cut 0 is the first, at the far end.
  fun centre(i: Int) = width - offcut - kerf / 2 - i * pitch
  out +=
    DiagramElement.Polygon(
      listOf(x0 + width to y0, x0 + width to table, x0 + width - offcut to table),
      null,
      null,
    )
  for (i in 1..b.perBlank) {
    val right = centre(i - 1) - kerf / 2
    val left = right - strip
    out +=
      DiagramElement.Polygon(
        listOf(
          x0 + left to table,
          x0 + right to table,
          x0 + right + offcut to y0,
          x0 + left + offcut to y0,
        ),
        fill,
        null,
      )
  }
  val remnant = centre(b.perBlank) - kerf / 2
  out +=
    DiagramElement.Polygon(
      listOf(x0 to table, x0 + remnant to table, x0 + remnant + offcut to y0, x0 to y0),
      null,
      null,
    )
  for (i in 0..b.perBlank) {
    val c = x0 + centre(i)
    out += DiagramElement.Line(c, table, c + offcut, y0, dashed = true)
  }
  // Just under the table at the first cut's foot, so the fence advance keeps the room above its
  // own short measurement and the name sits by its cut, well above the measurements below.
  out += DiagramElement.Text(x0 + centre(0) - LABEL_HEIGHT, table + LABEL_HEIGHT, "Cut 1")
  val row = table + ROW
  val above = y0 - LABEL_HEIGHT / 2
  out +=
    DiagramElement.Dimension(
      x0 + centre(1) + offcut,
      above,
      x0 + centre(0) + offcut,
      above,
      g.fp(b.bevel.fenceAdvance),
    )
  out += DiagramElement.Dimension(x0, row, x0 + remnant, row, g.fp(b.remnant(g.profile.kerf)))
  val under = row + ROW
  out += DiagramElement.Dimension(x0, under, x0 + width, under, g.fp(b.part.width))
  return under + DIMENSION_GAP
}

/** The blank `width × t` at ([x0], [y0]) in outline, with the fence at its left and the table. */
private fun fenceAndTable(
  x0: Double,
  y0: Double,
  width: Double,
  t: Double,
  out: MutableList<DiagramElement>,
) {
  out += DiagramElement.Box(x0 - FENCE, y0 - FENCE, FENCE, t + FENCE, null, null)
  out += DiagramElement.Text(x0 - FENCE, y0 - FENCE - FENCE_NAME_LIFT, "Fence")
  out += DiagramElement.Line(x0 - FENCE, y0 + t, x0 + width + FENCE, y0 + t)
  out += DiagramElement.Box(x0, y0, width, t, null, null)
}

/**
 * Draws [b] lying flat, its base face down, with its top-left corner at ([x0], [y0]): the triangle
 * filled between the two bevels, which leave a flat as tall as the fence setting at each edge.
 * Returns the drawing's bottom.
 */
private fun triangleBlank(
  g: GuideContext,
  b: BevelBlank,
  x0: Double,
  y0: Double,
  out: MutableList<DiagramElement>,
): Double {
  val width = b.part.width.inches
  val t = b.part.height.inches
  val flat = b.bevel.fenceAdvance.inches
  out += DiagramElement.Text(x0, y0 - LABEL_HEIGHT, "${g.name(b.part.speciesId)} blank")
  out += DiagramElement.Box(x0, y0, width, t, null, null)
  val ridge = x0 + width / 2 to y0
  val leftFoot = x0 to y0 + t - flat
  val rightFoot = x0 + width to y0 + t - flat
  out +=
    DiagramElement.Polygon(
      listOf(x0 to y0 + t, x0 + width to y0 + t, rightFoot, ridge, leftFoot),
      colour(g, b.part.speciesId),
      null,
    )
  out += DiagramElement.Line(leftFoot.first, leftFoot.second, ridge.first, ridge.second, true)
  out += DiagramElement.Line(rightFoot.first, rightFoot.second, ridge.first, ridge.second, true)
  val below = y0 + t + DIMENSION_GAP
  out += DiagramElement.Dimension(x0, below, x0 + width, below, g.fp(b.part.width))
  return below + DIMENSION_GAP
}

/**
 * The band's cross-section, its sub-panels drawn a little apart so the zigzag between them shows,
 * each named and measured at its widest, coloured by wood. The legend is data that the renderer
 * draws apart from the drawing. The drawing ends at its lowest dimension line.
 */
internal fun bandDiagram(g: GuideContext, band: Band): Diagram {
  val elements = mutableListOf<DiagramElement>()
  val top = MARGIN + LABEL_HEIGHT
  val height = band.height.inches
  val xs = band.subs.flatMap { s -> s.pieces.flatMap { p -> p.points.map { it.first } } }
  val x0 = xs.min()
  var right = MARGIN
  var bottom = top + height
  band.subs.forEachIndexed { k, sub ->
    val dx = MARGIN - x0 + k * SUB_PANEL_GAP
    for (piece in sub.pieces) {
      val points = piece.points.map { (x, y) -> dx + x to top + height - y }
      elements += DiagramElement.Polygon(points, colour(g, piece.speciesId), null)
    }
    val subXs = sub.pieces.flatMap { p -> p.points.map { dx + it.first } }
    val left = subXs.min()
    right = subXs.max()
    elements += DiagramElement.Text(left, MARGIN + LABEL_HEIGHT / 2, sub.panel.name)
    val y = top + height + DIMENSION_GAP * (1 + k % 2)
    elements += DiagramElement.Dimension(left, y, right, y, g.fp(sub.panel.width))
    bottom = maxOf(bottom, y)
  }
  val legend =
    listOf(band.top, band.left, band.right).distinct().map {
      LegendEntry(colour(g, it), g.name(it))
    }
  return Diagram(right + MARGIN, bottom + MARGIN, elements, legend)
}
