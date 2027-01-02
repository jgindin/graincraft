package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Leftovers
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.PlacedStrip
import com.gindin.graincraft.core.stock.PlanSection
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.leftovers
import com.gindin.graincraft.core.stock.text
import com.gindin.graincraft.core.stock.usable
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Rgb
import com.gindin.graincraft.core.wood.Woods
import kotlin.math.floor

/**
 * How to break down a planned piece, a section at a time: crosscut it, plane it, rip its strips,
 * then plane and cut to length the strips smaller than the section. [strips] holds at least those
 * the piece gives. A strip is named by its number in the diagram where its width alone would also
 * name others.
 */
fun cuttingSteps(
  planned: PlannedPiece,
  strips: List<StripNeed>,
  profile: ShopProfile,
  f: UnitFormatter,
): List<String> {
  val byId = strips.associateBy { it.id }
  var remaining = planned.piece.size.length
  return planned.sections.flatMapIndexed { i, section ->
    // A section that takes all that is left of the piece is already cut to length.
    val crosscut = section.length < remaining
    remaining -= section.length + profile.kerf
    val steps = sectionSteps(planned.piece.size.thickness, section, crosscut, byId, f)
    if (planned.sections.size == 1) steps
    else listOf("Section ${i + 1}: ${steps.first()}") + steps.drop(1)
  }
}

private fun sectionSteps(
  thickness: PieceThickness,
  section: PlanSection,
  crosscut: Boolean,
  strips: Map<Int, StripNeed>,
  f: UnitFormatter,
): List<String> = buildList {
  if (crosscut) {
    add("Crosscut ${f.format(section.length)} from the end without the label.")
  }
  val planedTo = f.formatFine(section.planedTo)
  when (thickness) {
    is PieceThickness.Rough -> add("Joint one edge, and plane to $planedTo.")
    is PieceThickness.Surfaced ->
      if (thickness.thickness > section.planedTo) add("Plane to $planedTo.")
  }
  val rips =
    section.strips
      .groupBy { it.rip }
      .map { (rip, alike) -> "${stripCount(alike.size)} ${f.formatFine(rip)} wide" }
  add("Rip ${joinAnd(rips)}.")
  addAll(planingSteps(section, f))
  addAll(lengthSteps(section, strips, f))
}

/** For the strips thinner than their section, which is planed to its thickest. */
private fun planingSteps(section: PlanSection, f: UnitFormatter): List<String> =
  section.strips
    .filter { it.thickness < section.planedTo }
    .groupBy { it.rip to it.thickness }
    .map { (cross, alike) ->
      val (rip, thickness) = cross
      // The width names these strips only when no strip that wide is left thicker.
      val which =
        if (section.strips.count { it.rip == rip } == alike.size) {
          "the ${f.formatFine(rip)} ${if (alike.size == 1) "strip" else "strips"}"
        } else {
          byNumber(alike)
        }
      "Plane $which to ${f.formatFine(thickness)} thick."
    }

/** For the strips shorter than their section. */
private fun lengthSteps(
  section: PlanSection,
  strips: Map<Int, StripNeed>,
  f: UnitFormatter,
): List<String> {
  // A count is enough when any strip off the saw will do.
  val alikeAcross = section.strips.distinctBy { it.rip to it.thickness }.size == 1
  return section.strips
    .groupBy { strips.getValue(it.stripId).length }
    .filterKeys { it < section.length }
    .map { (length, short) ->
      val which = if (alikeAcross) stripCount(short.size) else byNumber(short)
      "Cut $which to ${f.format(length)} long."
    }
}

private fun stripCount(n: Int): String = if (n == 1) "1 strip" else "$n strips"

/** `strip 2`, or `strips 2 and 3`. */
private fun byNumber(strips: List<PlacedStrip>): String {
  val word = if (strips.size == 1) "strip" else "strips"
  return "$word ${joinAnd(strips.map { "${it.number}" })}"
}

/** What the diagram and the steps call a strip: ids count from 0, and people from 1. */
private val PlacedStrip.number: Int
  get() = stripId + 1

/** The sizes of what is left, the end first; null when nothing is. */
fun leavesText(leftovers: Leftovers, f: UnitFormatter): String? {
  val sizes = (listOf(leftovers.end) + leftovers.edges).filterNotNull().map { it.text(f) }
  return if (sizes.isEmpty()) null else "Leaves ${joinAnd(sizes, ", and ")}"
}

/** Far enough under the sections' sizes that the whole length's label has a row of its own. */
private const val LENGTH_DROP = 4 * DIMENSION_GAP

/**
 * The piece's wide face, its length across with the labelled end at the left. Sections are cut from
 * the right, so the end left over keeps the label. A strip's box carries its id in [strips] plus
 * one, since people count from 1; the leftovers are hatched, and what is lost to the saw, the
 * jointed edge and the ends of short strips is left blank.
 *
 * Across the board everything is in proportion, and stretched when a strip is too narrow for its
 * number ([Across]). Along it, only the order of the ends and cuts matters at the saw, so a long
 * stretch between two of them is shortened and marked as broken ([Along]), and the whole of a long
 * piece shows at once. The measurements give the true sizes.
 */
fun cuttingDiagram(
  planned: PlannedPiece,
  strips: List<StripNeed>,
  woods: Woods,
  profile: ShopProfile,
  f: UnitFormatter,
): Diagram {
  val size = planned.piece.size
  val kerf = profile.kerf
  val lengths = strips.associate { it.id to it.length }
  val spans = sectionSpans(planned, kerf)
  val left = leftovers(size, planned.sections, profile)
  val along = Along(endsAndCuts(planned, spans, lengths, left))
  val fill = woods.byId(planned.piece.woodId)?.raw?.base
  val across = Across(planned.sections.flatMap { it.strips }.minOf { it.rip }, kerf)
  // A rough board's allowance comes off the edge that is jointed.
  val jointed = size.width - size.usable(profile).width
  val face = Face(along, across, lengths, fill, jointed, kerf)
  val top = across.at(Length.ZERO)
  val bottom = across.at(size.width)
  val right = along.at(size.length)
  val sectionY = bottom + DIMENSION_GAP
  val elements =
    mutableListOf<DiagramElement>(
      DiagramElement.Text(MARGIN, MARGIN + LABEL_HEIGHT / 2, planned.piece.label.toString()),
    )
  left.end?.let { elements += face.leftover(Length.ZERO, Length.ZERO, it) }
  for ((i, span) in spans.withIndex()) {
    val further = spans.size - 1 - i
    // Sections run from the right. A middle one, or the only one, goes by where it is drawn.
    val fromLeft =
      if (i == further) along.at(span.start) - MARGIN < right - along.at(span.end) else i > further
    elements += face.section(planned.sections[i], left.edges[i], span, fromLeft)
    if (span.start > Length.ZERO) {
      val cut = along.at(maxOf(span.start - kerf / 2, Length.ZERO))
      elements += DiagramElement.Line(cut, top, cut, bottom, dashed = true)
    }
    val length = f.format(span.end - span.start)
    elements +=
      DiagramElement.Dimension(along.at(span.start), sectionY, along.at(span.end), sectionY, length)
  }
  along.breaks.forEach { elements += it.lines(top, bottom) }
  val lengthY = sectionY + LENGTH_DROP
  val widthX = right + DIMENSION_GAP
  elements += DiagramElement.Dimension(MARGIN, lengthY, right, lengthY, f.format(size.length))
  elements += DiagramElement.Dimension(widthX, top, widthX, bottom, f.format(size.width))
  return Diagram(widthX + MARGIN, lengthY + MARGIN, elements)
}

/** Where a section starts and ends along the board, from the labelled end. */
private class Span(val start: Length, val end: Length)

private fun sectionSpans(planned: PlannedPiece, kerf: Length): List<Span> {
  var end = planned.piece.size.length
  return planned.sections.map { section ->
    val start = end - section.length
    Span(start, end).also { end = start - kerf }
  }
}

/** Every place along the board where something ends or is cut. */
private fun endsAndCuts(
  planned: PlannedPiece,
  spans: List<Span>,
  lengths: Map<Int, Length>,
  left: Leftovers,
): List<Length> =
  listOf(Length.ZERO, planned.piece.size.length) +
    listOfNotNull(left.end?.length) +
    spans.flatMapIndexed { i, span ->
      val strips = planned.sections[i].strips.map { span.end - lengths.getValue(it.stripId) }
      strips + span.start + span.end
    }

/** The longest a stretch is drawn, and what a longer one is shortened to: room for a number. */
private val LONGEST_STRETCH = Length.inches(6)

/**
 * Where a place along the board is drawn. A stretch between two neighbouring [places] is drawn to
 * scale up to [LONGEST_STRETCH], and a longer one that long with a break in its middle, so every
 * place keeps its order.
 */
private class Along(places: List<Length>) {
  private class Stretch(val from: Length, val to: Length, val saved: Length)

  private val stretches: List<Stretch> = run {
    var saved = Length.ZERO
    places.distinct().sorted().zipWithNext { from, to ->
      Stretch(from, to, saved).also { saved += shortenedBy(from, to) }
    }
  }

  /** The break marks, from the labelled end. */
  val breaks: List<BreakMark> =
    stretches
      .filter { shortenedBy(it.from, it.to) > Length.ZERO }
      .map { BreakMark(MARGIN + (it.from - it.saved + LONGEST_STRETCH / 2).inches) }

  private fun shortenedBy(from: Length, to: Length): Length =
    maxOf(to - from - LONGEST_STRETCH, Length.ZERO)

  /** [place], an end or a cut or within a stretch drawn to scale, in the drawing. */
  fun at(place: Length): Double {
    val stretch = stretches.firstOrNull { place < it.to } ?: stretches.last()
    val shortened = if (place < stretch.to) Length.ZERO else shortenedBy(stretch.from, stretch.to)
    return MARGIN + (place - stretch.saved - shortened).inches
  }
}

/**
 * The height a strip needs to hold its number. The canvas draws a label 15 dp tall, in the theme's
 * `labelSmall`, and a wide drawing at 15 dp an inch or, to spare a sliver of scrolling, a little
 * under: so an inch, and a tenth to spare.
 */
private const val NUMBER_HEIGHT = 1.1

/** From one strip's number to the next: `LabelPlacer` keeps a fifth of a label between the two. */
private const val NUMBER_PITCH = 1.2 * NUMBER_HEIGHT

/** The most a board is stretched, so that one of very thin strips isn't drawn absurdly tall. */
private const val MOST_STRETCH = 4.0

/**
 * Where a place across the board is drawn, from its top edge. One factor stretches it all, strips,
 * kerfs and offcuts alike, until the [narrowest] strips hold their numbers, a [kerf] apart.
 */
private class Across(narrowest: Length, kerf: Length) {
  private val stretch =
    maxOf(NUMBER_HEIGHT / narrowest.inches, NUMBER_PITCH / (narrowest + kerf).inches)
      .coerceIn(1.0, MOST_STRETCH)

  fun at(place: Length): Double = MARGIN + LABEL_HEIGHT + place.inches * stretch
}

/** Half the width of the gap in a break, and how far its edges lean either way. */
private const val BREAK_GAP = 0.15
private const val BREAK_LEAN = 0.12

/** The height of one slope of a break's zigzag, short enough that a narrow strip shows it. */
private const val BREAK_SLOPE = 0.5

/** The break mark with its middle at [x]: two zigzag edges with a gap between them. */
private class BreakMark(val x: Double) {
  fun leftEdge(from: Double, to: Double) = zigzag(x - BREAK_GAP, from, to)

  fun rightEdge(from: Double, to: Double) = zigzag(x + BREAK_GAP, from, to)

  /** Both edges between two heights: over the whole width, they also cross what is blank. */
  fun lines(from: Double, to: Double): List<DiagramElement.Line> =
    listOf(leftEdge(from, to), rightEdge(from, to)).flatMap { edge ->
      edge.zipWithNext { (x1, y1), (x2, y2) -> DiagramElement.Line(x1, y1, x2, y2) }
    }

  /**
   * An edge's corners between the heights [from] and [to]. It is one zigzag down the whole board,
   * so the boxes it splits line up; a height between two corners is on the slope.
   */
  private fun zigzag(edge: Double, from: Double, to: Double): List<Pair<Double, Double>> {
    val board = MARGIN + LABEL_HEIGHT
    val first = floor((from - board) / BREAK_SLOPE).toInt() + 1
    val corners =
      generateSequence(first) { it + 1 }.map { board + it * BREAK_SLOPE }.takeWhile { it < to }
    return (sequenceOf(from) + corners + to)
      .map { edge + lean((it - board) / BREAK_SLOPE) to it }
      .toList()
  }

  /** How far the edge leans [slopes] slopes down the board; every other one leans back. */
  private fun lean(slopes: Double): Double {
    val whole = floor(slopes)
    val within = (slopes - whole) * 2 - 1
    return BREAK_LEAN * if (whole.toInt() % 2 == 0) within else -within
  }
}

/**
 * The boxes on a piece's face, each placed by how far it is along the board from the labelled end
 * and across it from the top.
 */
private class Face(
  private val along: Along,
  private val across: Across,
  private val lengths: Map<Int, Length>,
  private val fill: Rgb?,
  private val jointed: Length,
  private val kerf: Length,
) {
  /**
   * The strips of the section at [span], then its [edge] offcut beyond the last rip. The number of
   * a strip that a break splits is on its left side when [fromLeft], else on its right one. A
   * number with no room is written outside the board, and its leader comes in from the margin
   * nearer to that side. So with two sections it comes from the strip's own end of the board and
   * crosses no other strip. It may cross one when the strip's section is between two others, or
   * when the strip is too short to be split and lies past the middle of the drawing.
   */
  fun section(
    section: PlanSection,
    edge: PieceSize?,
    span: Span,
    fromLeft: Boolean,
  ): List<DiagramElement> {
    var y = jointed
    val strips =
      section.strips.flatMap { strip ->
        val length = lengths.getValue(strip.stripId)
        val sides = box(span.end - length, y, length, strip.rip, hatched = false)
        y += strip.rip + kerf
        val numbered = if (fromLeft) 0 else sides.lastIndex
        sides.mapIndexed { i, side -> if (i == numbered) side.numbered(strip.number) else side }
      }
    return strips + edge?.let { leftover(span.start, y, it) }.orEmpty()
  }

  fun leftover(x: Length, y: Length, size: PieceSize): List<DiagramElement> =
    box(x, y, size.length, size.width, hatched = true)

  private fun DiagramElement.numbered(number: Int): DiagramElement =
    when (this) {
      is DiagramElement.Box -> copy(label = "$number")
      is DiagramElement.Polygon -> copy(label = "$number")
      else -> this
    }

  /** A box, or its sides from the left when breaks split it. */
  private fun box(
    x: Length,
    y: Length,
    w: Length,
    h: Length,
    hatched: Boolean,
  ): List<DiagramElement> {
    val left = along.at(x)
    val right = along.at(x + w)
    val top = across.at(y)
    val bottom = across.at(y + h)
    val breaks = along.breaks.filter { it.x > left && it.x < right }
    if (breaks.isEmpty()) {
      return listOf(DiagramElement.Box(left, top, right - left, bottom - top, fill, null, hatched))
    }
    val starts =
      listOf(listOf(left to top, left to bottom)) + breaks.map { it.rightEdge(top, bottom) }
    val ends =
      breaks.map { it.leftEdge(top, bottom) } + listOf(listOf(right to top, right to bottom))
    return starts.zip(ends).map { (start, end) ->
      DiagramElement.Polygon(end + start.reversed(), fill, null, hatched)
    }
  }
}
