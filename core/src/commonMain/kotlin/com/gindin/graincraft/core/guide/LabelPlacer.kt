package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.wood.Rgb
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/** Edges that touch are not an overlap; this absorbs the rounding in the diagrams' sums. */
private const val TOLERANCE = 1e-9

/** Most text keeps about four fifths of its line height above the baseline. */
private const val DEFAULT_ASCENT = 0.8

/** Two fifths of a line clears a dimension's end ticks at the sizes labels are drawn. */
private const val DEFAULT_GAP = 0.4

/** Half a gap between two labels, so two on one row never read as one. */
private const val LABEL_CLEARANCE = 0.5

/**
 * A plain line keeps an eighth of a gap clear: no text sits on a cut line, while a label centred on
 * a measurement can still sit beside the edge of a piece a line runs along.
 */
private const val LINE_CLEARANCE = 0.125

/** A dimension's ticks are half a gap each side of its line unless the renderer says otherwise. */
private const val DEFAULT_TICK = 0.5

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

  /**
   * How far a dimension's end ticks reach either side of its line, in inches at the scale drawn.
   * Each renderer draws its ticks at a fixed size, so it says how long they are.
   */
  fun tick(): Double = gap() * DEFAULT_TICK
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
 * text is drawn from. `fill` is the shape it sits on, for the ink, or null on the page; `leader` is
 * the path from the label to what it names when it had to move away, or null. `owner` is the index
 * in [PlacedDiagram.shapes] of the element it names, or null for a note. `onHatching` is whether it
 * sits on a hatched shape, where a renderer clears the hatching from behind it.
 */
data class PlacedLabel(
  val text: String,
  val x: Double,
  val y: Double,
  val width: Double,
  val height: Double,
  val fill: Rgb?,
  val leader: List<Pair<Double, Double>>?,
  val align: LabelAlign = LabelAlign.CENTRE,
  val owner: Int? = null,
  val onHatching: Boolean = false,
)

/**
 * The diagram's shapes and lines, its labels placed apart, and the grown bounds. `shapes` has every
 * element but the [DiagramElement.Text]s, with their labels removed (a dimension keeps its line
 * with an empty label), so a renderer draws each label once, from `labels`. Labels may grow the
 * drawing on any side; everything is moved so that the bounds start at 0, 0.
 */
data class PlacedDiagram(
  val width: Double,
  val height: Double,
  val shapes: List<DiagramElement>,
  val labels: List<PlacedLabel>,
)

/**
 * Places [diagram]'s labels in element order so that none comes near another label or overlaps a
 * filled shape, a line or a dimension other than its own. Each label takes the first of its
 * candidates that is clear, above or left of the drawing if need be; a label with none clear goes
 * on a tier above everything (when what it names is in the top half) or under it, with a leader
 * back to what it names that keeps off the other pieces and measurements, so a label always has a
 * place and the bounds grow to hold it. With a [limit], the width in inches a renderer has room
 * for, a label keeps between 0 and the limit wherever one of its places allows, so a drawing that
 * fits is not widened past its room by a label.
 */
fun place(diagram: Diagram, measure: LabelMeasure, limit: Double? = null): PlacedDiagram =
  Placer(diagram, measure, limit).run()

private class Placer(
  private val diagram: Diagram,
  private val measure: LabelMeasure,
  private val limit: Double?,
) {
  private val gap = measure.gap()
  private val elements = diagram.elements
  private val shapeIndex: List<Int?> = run {
    var next = 0
    elements.map { if (it is DiagramElement.Text) null else next++ }
  }
  /**
   * The filled shapes and strokes, built once and bucketed by area, with the labels and leaders
   * added as they are placed, so a label checks only what is near it.
   */
  private val obstacles = Obstacles()

  init {
    elements.forEachIndexed { i, e ->
      filledBounds(e)?.let { obstacles.add(it, i) }
      strokeBounds(e, measure.tick(), gap)?.let { obstacles.add(it, i) }
    }
  }

  private val drawing = elements.mapNotNull(::bounds)
  private val left = drawing.minOfOrNull { it.x } ?: 0.0
  private val right = drawing.maxOfOrNull { it.right } ?: diagram.width
  private var top = drawing.minOfOrNull { it.y } ?: 0.0
  private var bottom = drawing.maxOfOrNull { it.bottom } ?: 0.0
  private val middle = (top + bottom) / 2
  private val foot = bottom
  private val labels = mutableListOf<PlacedLabel>()

  fun run(): PlacedDiagram {
    for ((index, element) in elements.withIndex()) {
      val request = request(element, measure, gap) ?: continue
      val label = clearSpot(index, request) ?: tier(index, request)
      labels += label
      // A placed label and its leader are in the way of every later label, whoever owns them.
      obstacles.add(Rect(label.x, label.y, label.width, label.height).grown(gap * LABEL_CLEARANCE))
      label.leader.orEmpty().zipWithNext().forEach { (a, b) ->
        pointsBounds(listOf(a, b))?.let { obstacles.add(it.grown(gap * LINE_CLEARANCE)) }
      }
    }
    return moved()
  }

  private fun clearSpot(index: Int, r: Request): PlacedLabel? {
    val clear =
      r.candidates.firstOrNull { c ->
        withinLimit(c) && obstacles.none(c, index) { it.overlaps(c) }
      } ?: return null
    val onShape = r.inside && clear === r.candidates.first()
    val fill = r.fill(onShape)
    return PlacedLabel(
      r.text,
      clear.x,
      clear.y,
      clear.w,
      clear.h,
      fill,
      null,
      clear.align,
      owner(index),
      onHatching = onShape && elements[index].isHatched,
    )
  }

  /**
   * On a new row above everything when what it names is in the top half, else under everything, at
   * the label's first choice of x, else at the drawing's left or right edge, whichever lets a
   * straight leader reach it without crossing a piece, a measurement or a label. When none does,
   * the leader goes out to the nearer side of the drawing and along its margin.
   */
  private fun tier(index: Int, r: Request): PlacedLabel {
    val first = r.candidates.first()
    val (ax, ay) = r.anchor
    val above = ay < middle
    // Labels placed beside the drawing count too, so a tier is clear of them.
    labels.forEach {
      top = minOf(top, it.y)
      bottom = max(bottom, it.y + it.height)
    }
    val y = if (above) top - gap - first.h else bottom + gap
    if (above) top = y else bottom = y + first.h
    val edge = if (above) y + first.h else y
    val straight =
      listOf(first.x, left, right - first.w)
        .map { limited(it, first.w) }
        .firstNotNullOfOrNull { x ->
          val from = ax.coerceIn(x, x + first.w) to edge
          val path = checkNotNull(pointsBounds(listOf(from, r.anchor)))
          val clear = obstacles.none(path, index) { it.crosses(from, r.anchor) }
          if (clear) x to listOf(from, r.anchor) else null
        }
    val (x, leader) =
      straight
        ?: run {
          val toLeft = ax - left <= right - ax
          val margin = limited(if (toLeft) left - gap else right + gap, 0.0)
          val x = limited(if (toLeft) margin else margin - first.w, first.w)
          x to listOf(margin to edge, margin to ay, r.anchor)
        }
    // A caption written under the drawing names no one piece, so on a tier it stands alone rather
    // than pointing at a blank spot; a note written beside a piece keeps a leader to its spot.
    val caption = !r.named && ay > foot
    val drawn = if (caption) null else leader
    return PlacedLabel(r.text, x, y, first.w, first.h, null, drawn, first.align, owner(index))
  }

  private fun owner(index: Int) = shapeIndex[index]

  private fun withinLimit(c: Rect) =
    limit == null || (c.x >= -TOLERANCE && c.right <= limit + TOLERANCE)

  /** [x] moved so that a label [w] wide starting there keeps within the limit, if it can. */
  private fun limited(x: Double, w: Double): Double =
    limit?.let { x.coerceIn(0.0, max(0.0, it - w)) } ?: x

  /** Everything moved so that labels and leaders past the top or left keep a gap from the edge. */
  private fun moved(): PlacedDiagram {
    val xs = labels.flatMap { l -> listOf(l.x) + l.leader.orEmpty().map { it.first } }
    val ys = labels.flatMap { l -> listOf(l.y) + l.leader.orEmpty().map { it.second } }
    val dx = xs.minOrNull()?.takeIf { it < -TOLERANCE }?.let { gap - it } ?: 0.0
    val dy = ys.minOrNull()?.takeIf { it < -TOLERANCE }?.let { gap - it } ?: 0.0
    val farX = labels.flatMap { l -> listOf(l.x + l.width) + l.leader.orEmpty().map { it.first } }
    val farY = labels.flatMap { l -> listOf(l.y + l.height) + l.leader.orEmpty().map { it.second } }
    val width = max(diagram.width, (farX.maxOrNull() ?: 0.0) + gap) + dx
    val height = max(diagram.height, (farY.maxOrNull() ?: 0.0) + gap) + dy
    val shapes = elements.mapNotNull(::withoutLabel).map { it.moved(dx, dy) }
    val placed = labels.map { l ->
      l.copy(
        x = l.x + dx,
        y = l.y + dy,
        leader = l.leader?.map { (px, py) -> px + dx to py + dy },
      )
    }
    return PlacedDiagram(width, height, shapes, placed)
  }
}

/** Edge of the square buckets [Obstacles] sorts rects into, in inches. */
private const val BUCKET = 2.0

/** A rect too big for this many buckets is checked against every query instead. */
private const val MAX_BUCKETS = 256

/**
 * The rects a label keeps clear of, each with the element it belongs to, or none, sorted into
 * square buckets so a query looks only at rects whose buckets its own box touches. A rect that can
 * overlap or be crossed inside a box shares a bucket with it, so a query sees every rect that can
 * matter.
 */
private class Obstacles {
  private val buckets = HashMap<Long, MutableList<Owned>>()
  private val large = mutableListOf<Owned>()

  private class Owned(val rect: Rect, val owner: Int)

  fun add(rect: Rect, owner: Int = -1) {
    val owned = Owned(rect, owner)
    val xs = cell(rect.x)..cell(rect.right)
    val ys = cell(rect.y)..cell(rect.bottom)
    if ((xs.last - xs.first + 1L) * (ys.last - ys.first + 1L) > MAX_BUCKETS) {
      large += owned
      return
    }
    for (cx in xs) for (cy in ys) buckets.getOrPut(key(cx, cy)) { mutableListOf() } += owned
  }

  /** Whether no rect near [box] but [owner]'s own passes [hit]. */
  fun none(box: Rect, owner: Int, hit: (Rect) -> Boolean): Boolean {
    fun clear(near: List<Owned>) = near.none { it.owner != owner && hit(it.rect) }
    val xs = cell(box.x)..cell(box.right)
    val ys = cell(box.y)..cell(box.bottom)
    // A box over more buckets than are filled, such as a long leader's, reads them all instead.
    val near =
      if ((xs.last - xs.first + 1L) * (ys.last - ys.first + 1L) > buckets.size) {
        buckets.values.asSequence()
      } else {
        xs.asSequence().flatMap { cx -> ys.asSequence().mapNotNull { buckets[key(cx, it)] } }
      }
    return clear(large) && near.all(::clear)
  }

  private fun cell(v: Double): Int = floor(v / BUCKET).toInt()

  private fun key(cx: Int, cy: Int): Long =
    (cx.toLong() shl Int.SIZE_BITS) or (cy.toLong() and MASK)

  private companion object {
    const val MASK = 0xFFFFFFFFL
  }
}

private fun DiagramElement.moved(dx: Double, dy: Double): DiagramElement =
  if (dx == 0.0 && dy == 0.0) {
    this
  } else {
    when (this) {
      is DiagramElement.Box -> copy(x = x + dx, y = y + dy)
      is DiagramElement.Polygon -> copy(points = points.map { (x, y) -> x + dx to y + dy })
      is DiagramElement.Arc -> copy(x = x + dx, y = y + dy)
      is DiagramElement.Line -> copy(x1 = x1 + dx, y1 = y1 + dy, x2 = x2 + dx, y2 = y2 + dy)
      is DiagramElement.Dimension -> copy(x1 = x1 + dx, y1 = y1 + dy, x2 = x2 + dx, y2 = y2 + dy)
      is DiagramElement.Text -> copy(x = x + dx, y = y + dy)
    }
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

  fun grown(by: Double) = Rect(x - by, y - by, w + 2 * by, h + 2 * by, align)

  /** Whether the segment from [a] to [b] passes through the inside of this box (Liang-Barsky). */
  fun crosses(a: Pair<Double, Double>, b: Pair<Double, Double>): Boolean {
    val (x1, y1) = a
    val dx = b.first - x1
    val dy = b.second - y1
    val ps = listOf(-dx, dx, -dy, dy)
    val qs =
      listOf(
        x1 - x - TOLERANCE,
        right - TOLERANCE - x1,
        y1 - y - TOLERANCE,
        bottom - TOLERANCE - y1,
      )
    var enter = 0.0
    var leave = 1.0
    for ((p, q) in ps.zip(qs)) {
      if (p == 0.0) {
        if (q < 0) return false
      } else if (p < 0) {
        enter = max(enter, q / p)
      } else {
        leave = minOf(leave, q / p)
      }
    }
    return enter < leave
  }
}

/**
 * One label to place: its candidates in order of preference, the point it names, whether the first
 * candidate is inside its own shape, whose fill then sets the ink, and whether it names something a
 * leader can point to (a note does not, though its spot may be beside a piece).
 */
private class Request(
  val text: String,
  val candidates: List<Rect>,
  val anchor: Pair<Double, Double>,
  val inside: Boolean = false,
  private val ownFill: Rgb? = null,
  val named: Boolean = true,
) {
  fun fill(onShape: Boolean) = if (onShape) ownFill else null
}

private fun request(e: DiagramElement, measure: LabelMeasure, gap: Double): Request? =
  when (e) {
    is DiagramElement.Box ->
      e.label?.let { shapeRequest(it, Rect(e.x, e.y, e.w, e.h), e.fill, e.atLeft, measure, gap) }
    is DiagramElement.Polygon ->
      e.label?.let { text ->
        pointsBounds(e.points)?.let { shapeRequest(text, it, e.fill, e.atLeft, measure, gap) }
      }
    is DiagramElement.Dimension -> dimensionRequest(e, measure, gap)
    is DiagramElement.Text -> textRequest(e, measure, gap)
    is DiagramElement.Arc,
    is DiagramElement.Line -> null
  }

/**
 * Centred inside its shape when it fits there, or at most a gap from its left end for a label
 * [atLeft]; else centred above it, else below.
 */
private fun shapeRequest(
  text: String,
  b: Rect,
  fill: Rgb?,
  atLeft: LabelAtLeft?,
  measure: LabelMeasure,
  gap: Double,
): Request {
  val (w, h) = measure.size(text)
  val cx = b.x + b.w / 2
  val cy = b.y + b.h / 2
  val fits = w <= b.w + TOLERANCE && h <= b.h + TOLERANCE
  val inside =
    if (atLeft == null) Rect(cx - w / 2, cy - h / 2, w, h)
    else Rect(b.x + minOf(gap, (b.w - w) / 2), cy - h / 2, w, h, LabelAlign.START)
  val candidates =
    listOfNotNull(
      if (fits) inside else null,
      Rect(cx - w / 2, b.y - gap - h, w, h),
      Rect(cx - w / 2, b.bottom + gap, w, h),
    )
  return Request(text, candidates, atLeft?.leaderTo ?: (cx to cy), fits, fill)
}

/**
 * Centred beside the middle of the line (above, then below, for a level line, or the other way
 * round if it says so, from the line's start when it is wider than the line; right, then left, for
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
      val above = Rect(mx - w / 2, my - gap - h, w, h)
      // Too wide for the line it is under, it starts with it, clear of the line before.
      val start = minOf(d.x1, d.x2)
      val belowX = if (d.labelBelow && w > abs(d.x2 - d.x1) + TOLERANCE) start else mx - w / 2
      val below = Rect(belowX, my + gap, w, h)
      listOf(
        if (d.labelBelow) below else above,
        if (d.labelBelow) above else below,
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
private fun textRequest(t: DiagramElement.Text, measure: LabelMeasure, gap: Double): Request {
  val (w, h) = measure.size(t.text)
  val top = t.y - measure.ascent(t.text)
  val start = LabelAlign.START
  val line = h + gap * LABEL_CLEARANCE
  val candidates =
    listOf(
      Rect(t.x, top, w, h, start),
      Rect(t.x, top - line, w, h, start),
      Rect(t.x, top + line, w, h, start),
    )
  return Request(t.text, candidates, t.x to t.y, named = false)
}

/**
 * The room a stroke keeps clear: a dimension's line and the ticks across its ends, or a plain line
 * with a little room either side.
 */
private fun strokeBounds(e: DiagramElement, tick: Double, gap: Double): Rect? =
  when (e) {
    is DiagramElement.Dimension -> pointsBounds(listOf(e.x1 to e.y1, e.x2 to e.y2))?.grown(tick)
    is DiagramElement.Line ->
      pointsBounds(listOf(e.x1 to e.y1, e.x2 to e.y2))?.grown(gap * LINE_CLEARANCE)
    else -> null
  }

private val DiagramElement.isHatched: Boolean
  get() = (this is DiagramElement.Box && hatched) || (this is DiagramElement.Polygon && hatched)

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
    is DiagramElement.Arc -> Rect(e.x, e.y, e.w, e.h)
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
    is DiagramElement.Box -> e.copy(label = null, atLeft = null)
    is DiagramElement.Polygon -> e.copy(label = null, atLeft = null)
    is DiagramElement.Dimension -> e.copy(label = "")
    is DiagramElement.Arc,
    is DiagramElement.Line -> e
    is DiagramElement.Text -> null
  }
