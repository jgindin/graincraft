package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.wood.Rgb
import kotlin.math.abs
import kotlin.math.roundToLong

private const val SVG_NAMESPACE = "http://www.w3.org/2000/svg"
private const val STROKE = "#333333"
private const val LABEL_PX = 11
private const val HATCH_PX = 6
private const val TICK_PX = 4.0
private const val CHAR_WIDTH = 0.6

/** Room beside a label, in pixels: a little more than a dimension's 4 px end ticks. */
private const val LABEL_GAP_PX = 4.32
private const val LINE_HEIGHT = 1.2

/** Wood fills are data colours, so a label on one picks dark or light ink by its luminance. */
private const val LIGHT_FILL_LUMINANCE = 0.18
private const val INK_ON_LIGHT = "#2A211A"
private const val INK_ON_DARK = "#F7F1E8"
private const val HUNDREDTHS = 100
private const val RGB_MASK = 0xFFFFFF
private const val HEX_DIGITS = 6
private const val HEX_RADIX = 16

/**
 * Draws a [Diagram] as a self-contained SVG string: plain shapes, species fills and labels, with no
 * external references, so a shop packet can embed it as is. Labels are drawn at a fixed [LABEL_PX],
 * placed apart by [place] at the size they are measured to take.
 */
object StageDiagramSvgBuilder {
  /**
   * The SVG's text size in inches: an average sans-serif letter is about 0.6 of the font size wide,
   * and a line 1.2 of it tall, so the placer leaves room for the text the viewer draws.
   */
  fun labelMeasure(pixelsPerInch: Double): LabelMeasure =
    object : LabelMeasure {
      override fun size(text: String) =
        text.length * CHAR_WIDTH * LABEL_PX / pixelsPerInch to
          LINE_HEIGHT * LABEL_PX / pixelsPerInch

      override fun gap() = LABEL_GAP_PX / pixelsPerInch

      override fun tick() = TICK_PX / pixelsPerInch
    }

  fun svg(diagram: Diagram, pixelsPerInch: Double = 24.0): String {
    val px = { inches: Double -> num(inches * pixelsPerInch) }
    val measure = labelMeasure(pixelsPerInch)
    val placed = place(diagram, measure)
    val out = StringBuilder()
    val w = px(placed.width)
    val h = px(placed.height)
    out.append("""<svg xmlns="$SVG_NAMESPACE" width="$w" height="$h" viewBox="0 0 $w $h"""")
    out.append(""" font-family="sans-serif" font-size="$LABEL_PX">""")
    hatchPatterns(diagram, out)
    for (element in placed.shapes) {
      when (element) {
        is DiagramElement.Box -> box(element, px, out)
        is DiagramElement.Polygon -> polygon(element, px, out)
        is DiagramElement.Line -> line(element, px, out)
        is DiagramElement.Arc -> arc(element, px, out)
        is DiagramElement.Dimension -> dimension(element, pixelsPerInch, out)
        is DiagramElement.Text -> Unit
      }
    }
    for (label in placed.labels) label(label, measure, px, out)
    out.append("</svg>")
    return out.toString()
  }

  /**
   * A label drawn from the edge of its box that [PlacedLabel.align] names, so text beside a line
   * hugs it however much narrower it is than measured, with a thin leader back to what it names
   * when it had to move.
   */
  private fun label(l: PlacedLabel, m: LabelMeasure, px: (Double) -> String, out: StringBuilder) {
    l.leader?.let { points ->
      val path = points.joinToString(" ") { (x, y) -> "${px(x)},${px(y)}" }
      out.append("""<polyline points="$path" fill="none" stroke="$STROKE"""")
      out.append(" stroke-width=\"0.5\"/>")
    }
    if (l.onHatching) {
      out.append("""<rect x="${px(l.x)}" y="${px(l.y)}" width="${px(l.width)}"""")
      out.append(""" height="${px(l.height)}" fill="${colour(l.fill)}" stroke="none"/>""")
    }
    val ink = inkOn(l.fill)
    val (x, anchor) =
      when (l.align) {
        LabelAlign.START -> l.x to "start"
        LabelAlign.CENTRE -> l.x + l.width / 2 to "middle"
        LabelAlign.END -> l.x + l.width to "end"
      }
    out.append("""<text x="${px(x)}" y="${px(l.y + m.ascent(l.text))}"""")
    out.append(""" text-anchor="$anchor" fill="${ink ?: STROKE}">""")
    out.append(escape(l.text)).append("</text>")
  }

  /**
   * One pattern per hatched fill colour, so a hatched shape keeps its species colour underneath.
   */
  private fun hatchPatterns(diagram: Diagram, out: StringBuilder) {
    val fills =
      diagram.elements
        .flatMap { e ->
          when {
            e is DiagramElement.Box && e.hatched -> listOf(e.fill)
            e is DiagramElement.Polygon && e.hatched -> listOf(e.fill)
            else -> emptyList()
          }
        }
        .distinct()
    if (fills.isEmpty()) return
    out.append("<defs>")
    for (fill in fills) {
      out.append("""<pattern id="${hatchId(fill)}" patternUnits="userSpaceOnUse"""")
      out.append(""" width="$HATCH_PX" height="$HATCH_PX" patternTransform="rotate(45)">""")
      out.append("""<path d="M0 0H${HATCH_PX}V${HATCH_PX}H0Z" fill="${colour(fill)}"/>""")
      out.append("""<path d="M0 0V$HATCH_PX" stroke="$STROKE" stroke-width="1.5"/>""")
      out.append("</pattern>")
    }
    out.append("</defs>")
  }

  private fun box(b: DiagramElement.Box, px: (Double) -> String, out: StringBuilder) {
    val fill = if (b.hatched) "url(#${hatchId(b.fill)})" else colour(b.fill)
    out.append("""<rect x="${px(b.x)}" y="${px(b.y)}" width="${px(b.w)}"""")
    out.append(""" height="${px(b.h)}" fill="$fill" stroke="$STROKE" stroke-width="1"/>""")
  }

  /** A closed path through the points. */
  private fun polygon(p: DiagramElement.Polygon, px: (Double) -> String, out: StringBuilder) {
    if (p.points.isEmpty()) return
    val fill = if (p.hatched) "url(#${hatchId(p.fill)})" else colour(p.fill)
    val d =
      p.points.withIndex().joinToString("") { (i, xy) ->
        (if (i == 0) "M" else "L") + px(xy.first) + " " + px(xy.second)
      }
    out.append("""<path d="${d}Z" fill="$fill" stroke="$STROKE" stroke-width="1"/>""")
  }

  private fun arc(a: DiagramElement.Arc, px: (Double) -> String, out: StringBuilder) {
    val curve = a.curve()
    fun point(p: Pair<Double, Double>) = "${px(p.first)} ${px(p.second)}"
    out.append("""<path d="M${point(curve.start)}Q${point(curve.control)} ${point(curve.end)}"""")
    out.append(""" fill="none" stroke="${inkOn(a.fill) ?: STROKE}" stroke-width="1"/>""")
  }

  private fun line(l: DiagramElement.Line, px: (Double) -> String, out: StringBuilder) {
    out.append("""<line x1="${px(l.x1)}" y1="${px(l.y1)}" x2="${px(l.x2)}" y2="${px(l.y2)}"""")
    out.append(""" stroke="$STROKE" stroke-width="1"""")
    if (l.dashed) out.append(" stroke-dasharray=\"4 3\"")
    out.append("/>")
  }

  /** A measuring line with end ticks across it; its label is placed with the others. */
  private fun dimension(d: DiagramElement.Dimension, ppi: Double, out: StringBuilder) {
    val x1 = d.x1 * ppi
    val y1 = d.y1 * ppi
    val x2 = d.x2 * ppi
    val y2 = d.y2 * ppi
    val horizontal = abs(x2 - x1) >= abs(y2 - y1)
    fun seg(ax: Double, ay: Double, bx: Double, by: Double) =
      out
        .append("""<line x1="${num(ax)}" y1="${num(ay)}" x2="${num(bx)}" y2="${num(by)}"""")
        .append(""" stroke="$STROKE" stroke-width="1"/>""")
    seg(x1, y1, x2, y2)
    if (horizontal) {
      seg(x1, y1 - TICK_PX, x1, y1 + TICK_PX)
      seg(x2, y2 - TICK_PX, x2, y2 + TICK_PX)
    } else {
      seg(x1 - TICK_PX, y1, x1 + TICK_PX, y1)
      seg(x2 - TICK_PX, y2, x2 + TICK_PX, y2)
    }
  }
}

/** The ink that shows on [fill], or null on the page. */
private fun inkOn(fill: Rgb?): String? = fill?.let {
  if (it.luminance > LIGHT_FILL_LUMINANCE) INK_ON_LIGHT else INK_ON_DARK
}

private fun hatchId(fill: Rgb?): String = "hatch-" + (fill?.let { hex(it) } ?: "none")

private fun colour(fill: Rgb?): String = fill?.let { "#" + hex(it) } ?: "none"

private fun hex(rgb: Rgb): String =
  (rgb.argb and RGB_MASK).toString(HEX_RADIX).padStart(HEX_DIGITS, '0').uppercase()

private fun escape(s: String): String =
  s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

/**
 * Two decimals at most, written the same on every platform (a Double's `toString` differs between
 * the JVM and Wasm).
 */
private fun num(v: Double): String {
  val hundredths = (v * HUNDREDTHS).roundToLong()
  val sign = if (hundredths < 0) "-" else ""
  val a = abs(hundredths)
  val whole = a / HUNDREDTHS
  val frac = a % HUNDREDTHS
  return when {
    frac == 0L -> "$sign$whole"
    frac % 10 == 0L -> "$sign$whole.${frac / 10}"
    else -> "$sign$whole.${frac.toString().padStart(2, '0')}"
  }
}
