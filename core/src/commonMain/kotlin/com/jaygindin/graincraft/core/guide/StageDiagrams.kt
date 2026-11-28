package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.layout.Point
import com.jaygindin.graincraft.core.layout.halfTurns

// Diagrams are in inches from the top-left corner, with a margin all round.
internal const val MARGIN = 0.5
private const val PANEL_GAP = 1.0
internal const val LABEL_HEIGHT = 0.6
internal const val DIMENSION_GAP = 0.5
private const val SWATCH = 0.4
private const val LEGEND_GAP = 0.3

private const val RECTANGLE_CORNERS = 4

/** An average label character's width in inches, for spacing the legend. */
private const val CHAR_WIDTH = 0.1

/**
 * Every panel's strip cross-section side by side, in glue-up order, coloured by species, with each
 * panel named and measured and a species legend underneath.
 */
internal fun glueDiagram(g: GuideContext, panels: List<GuidePanel>): Diagram {
  val elements = mutableListOf<DiagramElement>()
  val top = MARGIN + LABEL_HEIGHT
  val tallest = panels.maxOf { it.millHeight.inches }
  val dimensionY = top + tallest + DIMENSION_GAP
  var x = MARGIN
  for (panel in panels) {
    val name =
      when {
        panel.mortar && panel.name == "M" -> "Mortar"
        panel.name.all { it.isDigit() } -> "Panel ${panel.name}"
        else -> panel.name
      }
    elements += DiagramElement.Text(x, MARGIN + LABEL_HEIGHT / 2, name)
    var right = x
    for (strip in panel.strips) {
      val w = strip.millWidth.inches
      elements +=
        DiagramElement.Box(right, top, w, panel.millHeight.inches, colour(g, strip.speciesId), null)
      right += w
    }
    elements += DiagramElement.Dimension(x, dimensionY, right, dimensionY, g.f(panel.width))
    x = right + PANEL_GAP
  }
  val panelsRight = x - PANEL_GAP
  var legendX = MARGIN
  val legendY = dimensionY + DIMENSION_GAP
  val species = panels.flatMap { p -> p.strips.map { it.speciesId } }.distinct()
  for (id in species) {
    elements += DiagramElement.Box(legendX, legendY, SWATCH, SWATCH, colour(g, id), null)
    val name = g.name(id)
    elements += DiagramElement.Text(legendX + SWATCH + LEGEND_GAP / 2, legendY + SWATCH, name)
    legendX += SWATCH + LEGEND_GAP + name.length * CHAR_WIDTH + LEGEND_GAP
  }
  val width = maxOf(panelsRight, legendX) + MARGIN
  return Diagram(width, legendY + SWATCH + MARGIN, elements)
}

/**
 * A side view of the panel `cut` slices: the squaring cut at one end, then one dashed line per
 * slice, so the drawing shows exactly the slices to cut.
 */
internal fun crosscutDiagram(g: GuideContext, cut: Cut): Diagram {
  val panel = cut.panel
  val t = cut.thickness
  val slices = cut.count
  val top = MARGIN + LABEL_HEIGHT
  val height = cut.depth.inches
  val length = panel.length.inches
  val fill = colour(g, panel.strips.first().speciesId)
  val square = MARGIN + (g.profile.endTrim / 2).inches
  val pitch = (t + cut.kerf).inches
  val elements =
    mutableListOf<DiagramElement>(
      DiagramElement.Box(MARGIN, top, length, height, fill, panel.name),
      DiagramElement.Line(square, top, square, top + height),
      DiagramElement.Dimension(
        square,
        top - LABEL_HEIGHT / 2,
        square + t.inches,
        top - LABEL_HEIGHT / 2,
        g.f(t),
      ),
    )
  for (i in 1..slices) {
    val cut = square + i * pitch
    elements += DiagramElement.Line(cut, top, cut, top + height, dashed = true)
  }
  val dimensionY = top + height + DIMENSION_GAP
  elements +=
    DiagramElement.Dimension(MARGIN, dimensionY, MARGIN + length, dimensionY, g.f(panel.length))
  return Diagram(length + 2 * MARGIN, dimensionY + DIMENSION_GAP + MARGIN, elements)
}

/**
 * The glue-up from above, before its sides are trimmed: every piece of every row, with the rows
 * that are rotated 180° hatched. A rectangular piece is a box; any other shape a polygon.
 */
internal fun arrangeDiagram(g: GuideContext, a: Arrangement): Diagram {
  val elements = mutableListOf<DiagramElement>()
  val turned = halfTurns(a.pieces)
  for ((piece, hatched) in a.pieces.zip(turned)) {
    val x0 = piece.polygon.minOf { it.x.inches }
    val x1 = piece.polygon.maxOf { it.x.inches }
    val y0 = piece.polygon.minOf { it.y.inches }
    val y1 = piece.polygon.maxOf { it.y.inches }
    val fill = colour(g, piece.speciesId)
    elements +=
      if (isRectangle(piece.polygon)) {
        DiagramElement.Box(
          MARGIN + x0,
          MARGIN + y0,
          x1 - x0,
          y1 - y0,
          fill,
          null,
          hatched = hatched,
        )
      } else {
        val points = piece.polygon.map { MARGIN + it.x.inches to MARGIN + it.y.inches }
        DiagramElement.Polygon(points, fill, null, hatched = hatched)
      }
  }
  val length = a.length.inches
  val width = a.width.inches
  val below = MARGIN + width + DIMENSION_GAP
  val right = MARGIN + length + DIMENSION_GAP
  elements += DiagramElement.Dimension(MARGIN, below, MARGIN + length, below, g.f(a.length))
  elements += DiagramElement.Dimension(right, MARGIN, right, MARGIN + width, g.f(a.width))
  var height = below + DIMENSION_GAP
  if (turned.any { it }) {
    height += LABEL_HEIGHT
    elements += DiagramElement.Text(MARGIN, height, "Hatched rows are rotated 180°.")
  }
  return Diagram(right + LABEL_HEIGHT * 2 + MARGIN, height + MARGIN, elements)
}

/**
 * The cross-section of a glue-up of sticks, coloured by species, with the turned sticks hatched so
 * the turn shows: their strips lie across where the others stand up.
 */
internal fun stickTurnDiagram(g: GuideContext, s: StickGlue): Diagram {
  val top = MARGIN + LABEL_HEIGHT
  val name = g.label(s.panel).replaceFirstChar { it.uppercase() }
  val elements =
    mutableListOf<DiagramElement>(DiagramElement.Text(MARGIN, MARGIN + LABEL_HEIGHT / 2, name))
  for (f in s.faces) {
    elements +=
      DiagramElement.Box(
        MARGIN + f.x0,
        top + f.y0,
        f.x1 - f.x0,
        f.y1 - f.y0,
        colour(g, f.speciesId),
        null,
        hatched = f.turned,
      )
  }
  val width = s.panel.width.inches
  val dimensionY = top + s.panel.millHeight.inches + DIMENSION_GAP
  elements +=
    DiagramElement.Dimension(MARGIN, dimensionY, MARGIN + width, dimensionY, g.f(s.panel.width))
  var height = dimensionY + DIMENSION_GAP
  if (s.faces.any { it.turned }) {
    height += LABEL_HEIGHT
    elements += DiagramElement.Text(MARGIN, height, "Hatched sticks are turned 90°.")
  }
  return Diagram(width + 2 * MARGIN, height + MARGIN, elements)
}

/** Four corners, each sharing an x and a y with its neighbours, make an axis-aligned rectangle. */
private fun isRectangle(points: List<Point>): Boolean =
  points.size == RECTANGLE_CORNERS &&
    points.indices.all { i ->
      val p = points[i]
      val q = points[(i + 1) % points.size]
      p.x == q.x || p.y == q.y
    }

internal fun colour(g: GuideContext, speciesId: String) = g.woods.byId(speciesId)?.raw?.base
