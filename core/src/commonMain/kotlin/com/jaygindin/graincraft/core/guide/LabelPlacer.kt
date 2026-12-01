package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.wood.Rgb
import kotlin.math.abs
import kotlin.math.max

/** Edges that touch are not an overlap; this absorbs the rounding in the diagrams' sums. */
private const val TOLERANCE = 1e-9

/** Most text keeps about four fifths of its line height above the baseline. */
private const val DEFAULT_ASCENT = 0.8

/** Two fifths of a line clears a dimension's end ticks at the sizes labels are drawn. */
private const val DEFAULT_GAP = 0.4

/**
 * A label's width and height, in the diagram's inches at the scale it is drawn. Each renderer
 * measures with the font it really draws, so the placer never guesses a text's size.
 */
fun interface LabelMeasure {
  fun size(text: String): Pair<Double, Double>

  /** How far the baseline sits below the label's top, for a [DiagramElement.Text]'s anchor. */
  fun ascent(text: String): Double = size(text).second * DEFAULT_ASCENT

  /**
   * Room between a label and the line or shape it names, between tiers and round the grown bounds,
   * in inches at the scale drawn. Ticks and text are drawn at fixed pixel sizes, so the room
   * follows the text rather than the drawing's inches.
   */
  fun gap(): Double = size("0").second * DEFAULT_GAP
}

/**
 * The edge of its box a label's text is drawn from. A label beside a line or an anchor hugs it from
 * that edge, so the text stays next to what it names however much narrower it is than measured.
 */
enum class LabelAlign {
  START,
  CENTRE,
  END,
}

/**
 * A label at its place: `x`, `y` is its top-left in inches, and `align` the edge of that box its
 * text is drawn from. `fill` is the shape it sits on, for the ink, or null on the page; `leader`
 * runs from the label to what it names when it had to move away.
 */
data class PlacedLabel(
  val text: String,
  val x: Double,
  val y: Double,
  val width: Double,
  val height: Double,
  val fill: Rgb?,
  val leader: DiagramElement.Line?,
  val align: LabelAlign = LabelAlign.CENTRE,
)

/**
 * The diagram's shapes and lines as given, its labels placed apart, and the grown bounds. `shapes`
 * has every element but the [DiagramElement.Text]s, with their labels removed (a dimension keeps
 * its line with an empty label), so a renderer draws each label once, from `labels`.
 */
data class PlacedDiagram(
  val width: Double,
  val height: Double,
  val shapes: List<DiagramElement>,
  val labels: List<PlacedLabel>,
)

/**
 * Places [diagram]'s labels in element order so that none overlaps another label or a filled shape
 * other than its own. Each label takes the first of its candidates that is clear and on the page; a
 * label with none clear goes on a tier under everything so far, with a leader back to what it
 * names, so a label always has a place and the bounds grow to hold it.
 */
fun place(diagram: Diagram, measure: LabelMeasure): PlacedDiagram {
  val gap = measure.gap()
  val filled = diagram.elements.mapIndexedNotNull { i, e -> filledBounds(e)?.let { i to it } }
  var lowest = diagram.elements.mapNotNull(::bounds).maxOfOrNull { it.bottom } ?: 0.0
  val labels = mutableListOf<PlacedLabel>()
  val taken = mutableListOf<Rect>()
  for ((index, element) in diagram.elements.withIndex()) {
    val request = request(element, measure, gap) ?: continue
    val obstacles = filled.filter { it.first != index }.map { it.second } + taken
    val clear =
      request.candidates.firstOrNull { c ->
        c.x >= -TOLERANCE && c.y >= -TOLERANCE && obstacles.none { it.overlaps(c) }
      }
    val label =
      if (clear != null) {
        val onShape = request.inside && clear === request.candidates.first()
        val fill = request.fill(onShape)
        PlacedLabel(request.text, clear.x, clear.y, clear.w, clear.h, fill, null, clear.align)
      } else {
        tier(request, lowest, gap)
      }
    labels += label
    taken += Rect(label.x, label.y, label.width, label.height)
    lowest = max(lowest, label.y + label.height)
  }
  val width = labels.maxOfOrNull { it.x + it.width + gap } ?: 0.0
  val height = labels.maxOfOrNull { it.y + it.height + gap } ?: 0.0
  return PlacedDiagram(
    max(diagram.width, width),
    max(diagram.height, height),
    diagram.elements.mapNotNull(::withoutLabel),
    labels,
  )
}

/** Under everything so far, at the label's first choice of x kept on the page. */
private fun tier(r: Request, lowest: Double, gap: Double): PlacedLabel {
  val first = r.candidates.first()
  val x = max(0.0, first.x)
  val y = lowest + gap
  val (ax, ay) = r.anchor
  val leader = DiagramElement.Line(ax.coerceIn(x, x + first.w), ay.coerceIn(y, y + first.h), ax, ay)
  return PlacedLabel(r.text, x, y, first.w, first.h, null, leader, first.align)
}

/** A box on the page; for a label's candidate, `align` is the edge its text is drawn from. */
private class Rect(
  val x: Double,
  val y: Double,
  val w: Double,
  val h: Double,
  val align: LabelAlign = LabelAlign.CENTRE,
) {
  val right
    get() = x + w

  val bottom
    get() = y + h

  fun overlaps(o: Rect) =
    x < o.right - TOLERANCE &&
      o.x < right - TOLERANCE &&
      y < o.bottom - TOLERANCE &&
      o.y < bottom - TOLERANCE
}

/**
 * One label to place: its candidates in order of preference, the point it names, and whether the
 * first candidate is inside its own shape, whose fill then sets the ink.
 */
private class Request(
  val text: String,
  val candidates: List<Rect>,
  val anchor: Pair<Double, Double>,
  val inside: Boolean = false,
  private val ownFill: Rgb? = null,
) {
  fun fill(onShape: Boolean) = if (onShape) ownFill else null
}

private fun request(e: DiagramElement, measure: LabelMeasure, gap: Double): Request? =
  when (e) {
    is DiagramElement.Box ->
      e.label?.let { shapeRequest(it, Rect(e.x, e.y, e.w, e.h), e.fill, measure, gap) }
    is DiagramElement.Polygon ->
      e.label?.let { text ->
        pointsBounds(e.points)?.let { shapeRequest(text, it, e.fill, measure, gap) }
      }
    is DiagramElement.Dimension -> dimensionRequest(e, measure, gap)
    is DiagramElement.Text -> textRequest(e, measure)
    is DiagramElement.Line -> null
  }

/** Centred inside its shape when it fits there, else centred above it, else below. */
private fun shapeRequest(
  text: String,
  b: Rect,
  fill: Rgb?,
  measure: LabelMeasure,
  gap: Double,
): Request {
  val (w, h) = measure.size(text)
  val cx = b.x + b.w / 2
  val cy = b.y + b.h / 2
  val fits = w <= b.w + TOLERANCE && h <= b.h + TOLERANCE
  val candidates =
    listOfNotNull(
      if (fits) Rect(cx - w / 2, cy - h / 2, w, h) else null,
      Rect(cx - w / 2, b.y - gap - h, w, h),
      Rect(cx - w / 2, b.bottom + gap, w, h),
    )
  return Request(text, candidates, cx to cy, fits, fill)
}

/**
 * Centred beside the middle of the line (above, then below, for a level line; right, then left, for
 * an upright one), then past its far end, then past its near end. A label beside an end or an
 * upright line is drawn from the edge nearest the line.
 */
private fun dimensionRequest(
  d: DiagramElement.Dimension,
  measure: LabelMeasure,
  gap: Double,
): Request {
  val (w, h) = measure.size(d.label)
  val mx = (d.x1 + d.x2) / 2
  val my = (d.y1 + d.y2) / 2
  val candidates =
    if (abs(d.x2 - d.x1) >= abs(d.y2 - d.y1)) {
      listOf(
        Rect(mx - w / 2, my - gap - h, w, h),
        Rect(mx - w / 2, my + gap, w, h),
        Rect(max(d.x1, d.x2) + gap, my - h / 2, w, h, LabelAlign.START),
        Rect(minOf(d.x1, d.x2) - gap - w, my - h / 2, w, h, LabelAlign.END),
      )
    } else {
      listOf(
        Rect(mx + gap, my - h / 2, w, h, LabelAlign.START),
        Rect(mx - gap - w, my - h / 2, w, h, LabelAlign.END),
        Rect(mx - w / 2, max(d.y1, d.y2) + gap, w, h),
        Rect(mx - w / 2, minOf(d.y1, d.y2) - gap - h, w, h),
      )
    }
  return Request(d.label, candidates, mx to my)
}

/**
 * At its anchor, its baseline on `y` as written, then a line above, then a line below, always drawn
 * from its left edge as the text was written.
 */
private fun textRequest(t: DiagramElement.Text, measure: LabelMeasure): Request {
  val (w, h) = measure.size(t.text)
  val top = t.y - measure.ascent(t.text)
  val start = LabelAlign.START
  val candidates =
    listOf(
      Rect(t.x, top, w, h, start),
      Rect(t.x, top - h, w, h, start),
      Rect(t.x, top + h, w, h, start),
    )
  return Request(t.text, candidates, t.x to t.y)
}

private fun filledBounds(e: DiagramElement): Rect? =
  when (e) {
    is DiagramElement.Box -> if (e.fill != null) Rect(e.x, e.y, e.w, e.h) else null
    is DiagramElement.Polygon -> if (e.fill != null) pointsBounds(e.points) else null
    else -> null
  }

/** Every element's extent but a text's, which is placed as a label. */
private fun bounds(e: DiagramElement): Rect? =
  when (e) {
    is DiagramElement.Box -> Rect(e.x, e.y, e.w, e.h)
    is DiagramElement.Polygon -> pointsBounds(e.points)
    is DiagramElement.Line -> pointsBounds(listOf(e.x1 to e.y1, e.x2 to e.y2))
    is DiagramElement.Dimension -> pointsBounds(listOf(e.x1 to e.y1, e.x2 to e.y2))
    is DiagramElement.Text -> null
  }

private fun pointsBounds(points: List<Pair<Double, Double>>): Rect? {
  if (points.isEmpty()) return null
  val x = points.minOf { it.first }
  val y = points.minOf { it.second }
  return Rect(x, y, points.maxOf { it.first } - x, points.maxOf { it.second } - y)
}

private fun withoutLabel(e: DiagramElement): DiagramElement? =
  when (e) {
    is DiagramElement.Box -> e.copy(label = null)
    is DiagramElement.Polygon -> e.copy(label = null)
    is DiagramElement.Dimension -> e.copy(label = "")
    is DiagramElement.Line -> e
    is DiagramElement.Text -> null
  }
