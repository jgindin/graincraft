package com.jaygindin.graincraft.app.ui.diagram

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.core.guide.Diagram
import com.jaygindin.graincraft.core.guide.DiagramElement
import com.jaygindin.graincraft.core.guide.LabelAlign
import com.jaygindin.graincraft.core.guide.LabelMeasure
import com.jaygindin.graincraft.core.guide.PlacedDiagram
import com.jaygindin.graincraft.core.guide.PlacedLabel
import com.jaygindin.graincraft.core.guide.place
import com.jaygindin.graincraft.core.wood.Rgb
import kotlin.math.abs
import kotlin.math.max

/**
 * Labels keep their size whatever the scale, so below this a drawing shrinks under its own labels
 * (a label is then about an inch tall) and they float away from what they name: a wider drawing
 * scrolls instead. Here a 1/2" strip is still 7.5 dp wide.
 */
private const val MIN_DP_PER_INCH = 15f

/** Allows for the rounding between a fitted scale and the width it was fitted to. */
private const val FIT_SLACK_DP = 0.01f

/** Room kept on a refit for the part of the labels' overhang that shrinks with the drawing. */
private const val REFIT_MARGIN_DP = 1f

/** Refits after the first placing: the second catches what the first one's estimate missed. */
private const val REFITS = 2

private const val HATCH_SPACING_PX = 6f
private const val TICK_PX = 4f
private const val DASH_ON_PX = 4f
private const val DASH_OFF_PX = 3f

/** Wood fills are data colours, so a label on one picks dark or light ink by its luminance. */
private const val LIGHT_FILL_LUMINANCE = 0.18
private val INK_ON_LIGHT = Color(0xFF2A211A)
private val INK_ON_DARK = Color(0xFFF7F1E8)

/** A diagram with its labels placed for the scale it is drawn at, [dpPerInch]. */
internal data class FittedDiagram(val placed: PlacedDiagram, val dpPerInch: Float)

/**
 * [diagram] fitted to [width], with its labels measured in [style] and placed. Labels keep their
 * size in dp whatever the scale, so their size in inches, and where they fit, follows the scale;
 * and placing them can widen the drawing past [width]. The scale is fitted to the bare drawing, and
 * while the placed one is wider, at most twice more, fitted to leave room for what the labels add,
 * and the labels placed again. It never goes under [MIN_DP_PER_INCH]; a drawing still too wide then
 * scrolls sideways.
 */
internal fun placedFor(
  diagram: Diagram,
  width: Dp,
  measurer: TextMeasurer,
  style: TextStyle,
  density: Density,
): FittedDiagram {
  val bare = diagram.width.toFloat()
  val floor = MIN_DP_PER_INCH
  fun placeAt(dpPerInch: Float) =
    FittedDiagram(place(diagram, labelMeasure(measurer, style, density, dpPerInch)), dpPerInch)
  var fitted = placeAt(max(width.value / bare, floor))
  var previous: FittedDiagram? = null
  var refits = 0
  while (refits < REFITS && drawnWidth(fitted) > width.value + FIT_SLACK_DP) {
    val goal = width.value - REFIT_MARGIN_DP
    // Labels keep their size in dp, so the drawn width is the drawing's inches times the scale
    // plus a nearly fixed number of dp. The first refit takes the drawing's own width as the
    // slope; the second measures the slope from the two placings, since labels anchored in the
    // drawing move with it.
    val last = previous
    val slope =
      if (last == null) bare
      else (drawnWidth(fitted) - drawnWidth(last)) / (fitted.dpPerInch - last.dpPerInch)
    val refitted = max(fitted.dpPerInch - (drawnWidth(fitted) - goal) / slope, floor)
    if (refitted >= fitted.dpPerInch || !refitted.isFinite()) break
    previous = fitted
    fitted = placeAt(refitted)
    refits++
  }
  return if (drawnWidth(fitted) > width.value + FIT_SLACK_DP) {
    // Still too wide at the floor: the labels are placed again within the room, or within the
    // drawing itself where that is wider, so only the drawing scrolls and no label runs past it
    // to be cut off at the edge.
    val measure = labelMeasure(measurer, style, density, fitted.dpPerInch)
    val room = max(width.value / fitted.dpPerInch, bare) - measure.gap()
    FittedDiagram(place(diagram, measure, room), fitted.dpPerInch)
  } else {
    fitted
  }
}

private fun drawnWidth(f: FittedDiagram): Float = (f.placed.width * f.dpPerInch).toFloat()

/** Each label's size as the canvas draws it, in the diagram's inches at [dpPerInch]. */
private fun labelMeasure(
  measurer: TextMeasurer,
  style: TextStyle,
  density: Density,
  dpPerInch: Float,
): LabelMeasure {
  val pxPerInch = dpPerInch * density.density.toDouble()
  return object : LabelMeasure {
    override fun size(text: String): Pair<Double, Double> {
      val layout = measurer.measure(text, style, density = density)
      return layout.size.width / pxPerInch to layout.size.height / pxPerInch
    }

    override fun ascent(text: String): Double =
      measurer.measure(text, style, density = density).firstBaseline / pxPerInch

    override fun tick(): Double = TICK_PX / pxPerInch
  }
}

/** A scrollbar for [state] along the bottom of a sideways-scrolling diagram. */
@Composable
internal expect fun HorizontalScrollIndicator(state: ScrollState, modifier: Modifier = Modifier)

/**
 * A build-guide diagram, scaled to fit the width it is given, with its height following the placed
 * diagram's proportions. Labels are drawn at the theme's small label size whatever the scale and
 * placed apart for it; where fitting would shrink the drawing under its labels, it is drawn at the
 * smallest scale that keeps them in proportion and scrolls sideways, with a scrollbar under it.
 * Shapes are filled with the species' colours; strokes, leaders and loose text use the theme's ink
 * so the diagram reads in light and dark.
 */
@Composable
fun DiagramCanvas(diagram: Diagram, modifier: Modifier = Modifier) {
  val measurer = rememberTextMeasurer()
  val ink = MaterialTheme.colorScheme.onSurface
  val labelStyle = MaterialTheme.typography.labelSmall
  val density = LocalDensity.current
  if (diagram.width <= 0.0 || diagram.height <= 0.0) return
  BoxWithConstraints(modifier.fillMaxWidth().testTag("diagram-area")) {
    val available = maxWidth
    val fitted =
      remember(diagram, available, labelStyle, density) {
        placedFor(diagram, available, measurer, labelStyle, density)
      }
    val perInch = fitted.dpPerInch.dp
    val width = perInch * fitted.placed.width.toFloat()
    val height = perInch * fitted.placed.height.toFloat()
    val scroll = rememberScrollState()
    Column {
      Box(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
        Canvas(Modifier.size(width, height).testTag("diagram-canvas")) {
          val scale = fitted.dpPerInch * density.density
          val painter = DiagramPainter(this, measurer, labelStyle, ink, scale)
          fitted.placed.shapes.forEach(painter::draw)
          fitted.placed.labels.forEach(painter::label)
        }
      }
      // Only a drawing wider than its room scrolls, and then it says so.
      if (width > available) {
        HorizontalScrollIndicator(scroll, Modifier.testTag("diagram-scrollbar"))
      }
    }
  }
}

private class DiagramPainter(
  private val scope: DrawScope,
  private val measurer: TextMeasurer,
  private val style: TextStyle,
  private val ink: Color,
  private val scale: Float,
) {
  private fun px(inches: Double): Float = (inches * scale).toFloat()

  fun draw(element: DiagramElement) {
    when (element) {
      is DiagramElement.Box -> box(element)
      is DiagramElement.Polygon -> polygon(element)
      is DiagramElement.Line -> line(element)
      is DiagramElement.Dimension -> dimension(element)
      is DiagramElement.Text -> Unit
    }
  }

  private fun box(b: DiagramElement.Box) =
    with(scope) {
      val topLeft = Offset(px(b.x), px(b.y))
      val size = Size(px(b.w), px(b.h))
      b.fill?.let { drawRect(Color(it.argb), topLeft, size) }
      if (b.hatched) hatch(topLeft, size, labelInk(b.fill).copy(alpha = HATCH_ALPHA))
      drawRect(ink, topLeft, size, style = Stroke(width = 1f))
    }

  /** Drawn as a box is. */
  private fun polygon(p: DiagramElement.Polygon) =
    with(scope) {
      if (p.points.isEmpty()) return@with
      val corners = p.points.map { (x, y) -> Offset(px(x), px(y)) }
      val path =
        Path().apply {
          moveTo(corners.first().x, corners.first().y)
          corners.drop(1).forEach { lineTo(it.x, it.y) }
          close()
        }
      p.fill?.let { drawPath(path, Color(it.argb)) }
      if (p.hatched) {
        val left = corners.minOf { it.x }
        val top = corners.minOf { it.y }
        val size = Size(corners.maxOf { it.x } - left, corners.maxOf { it.y } - top)
        clipPath(path) {
          hatch(Offset(left, top), size, labelInk(p.fill).copy(alpha = HATCH_ALPHA))
        }
      }
      drawPath(path, ink, style = Stroke(width = 1f))
    }

  /**
   * A placed label drawn from the edge of its box that its `align` names, so text beside a line
   * hugs it, in ink chosen by the fill it sits on, with a hairline leader back to what it names
   * when it had to move.
   */
  fun label(l: PlacedLabel) =
    with(scope) {
      l.leader?.zipWithNext()?.forEach { (a, b) ->
        drawLine(
          ink,
          Offset(px(a.first), px(a.second)),
          Offset(px(b.first), px(b.second)),
          LEADER_PX,
        )
      }
      val layout = measurer.measure(l.text, style.copy(color = labelInk(l.fill)))
      val x =
        when (l.align) {
          LabelAlign.START -> px(l.x)
          LabelAlign.CENTRE -> px(l.x + l.width / 2) - layout.size.width / 2f
          LabelAlign.END -> px(l.x + l.width) - layout.size.width
        }
      drawText(layout, topLeft = Offset(x, px(l.y)))
    }

  /** Diagonal lines across the box, as the SVG's hatch pattern marks a rotated slice. */
  private fun hatch(topLeft: Offset, size: Size, colour: Color) =
    with(scope) {
      clipRect(topLeft.x, topLeft.y, topLeft.x + size.width, topLeft.y + size.height) {
        var d = -size.height
        while (d < size.width) {
          drawLine(
            colour,
            Offset(topLeft.x + d, topLeft.y + size.height),
            Offset(topLeft.x + d + size.height, topLeft.y),
            strokeWidth = HATCH_STROKE_PX,
          )
          d += HATCH_SPACING_PX
        }
      }
    }

  private fun line(l: DiagramElement.Line) =
    scope.drawLine(
      ink,
      Offset(px(l.x1), px(l.y1)),
      Offset(px(l.x2), px(l.y2)),
      strokeWidth = 1f,
      pathEffect =
        if (l.dashed) PathEffect.dashPathEffect(floatArrayOf(DASH_ON_PX, DASH_OFF_PX)) else null,
    )

  /** A measuring line with ticks across its ends; its label is placed with the others. */
  private fun dimension(d: DiagramElement.Dimension) =
    with(scope) {
      val a = Offset(px(d.x1), px(d.y1))
      val b = Offset(px(d.x2), px(d.y2))
      val horizontal = abs(b.x - a.x) >= abs(b.y - a.y)
      drawLine(ink, a, b, strokeWidth = 1f)
      val tick = if (horizontal) Offset(0f, TICK_PX) else Offset(TICK_PX, 0f)
      drawLine(ink, a - tick, a + tick, strokeWidth = 1f)
      drawLine(ink, b - tick, b + tick, strokeWidth = 1f)
    }

  private fun labelInk(fill: Rgb?): Color =
    when {
      fill == null -> ink
      fill.luminance > LIGHT_FILL_LUMINANCE -> INK_ON_LIGHT
      else -> INK_ON_DARK
    }

  private companion object {
    const val HATCH_ALPHA = 0.55f
    const val HATCH_STROKE_PX = 1.2f
    /** A leader is thinner than the drawing's lines, so it reads as a pointer, not an edge. */
    const val LEADER_PX = 0.75f
  }
}
