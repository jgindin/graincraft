package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Leftovers
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.PlacedStrip
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.leftovers
import com.gindin.graincraft.core.stock.stripLetters
import com.gindin.graincraft.core.stock.text
import com.gindin.graincraft.core.stock.usable
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Rgb
import com.gindin.graincraft.core.wood.Woods
import kotlin.math.floor
import kotlin.math.log2

/**
 * How to break down a planned piece, one operation at a time over all its sections, as a shop
 * works: every crosscut, then the jointing and planing, then the rips, then what the strips smaller
 * than their section still need. [strips] holds at least those the piece gives. Sections and strips
 * have the numbers and letters of [cuttingDiagram], and every strip is named where it is ripped, so
 * no later step names one the reader hasn't met.
 */
fun cuttingSteps(
  planned: PlannedPiece,
  strips: List<StripNeed>,
  profile: ShopProfile,
  f: UnitFormatter,
): List<CuttingStep> = StepWriter(planned, strips, profile, f).steps()

/** From this many neighbouring sections on, a list of them is a range. */
private const val SECTION_RANGE = 4

private class StepWriter(
  private val planned: PlannedPiece,
  strips: List<StripNeed>,
  private val profile: ShopProfile,
  private val f: UnitFormatter,
) {
  private val sections = planned.sections
  private val lengths = strips.associate { it.id to it.length }

  /** With one section there is no other to tell it from, so no step names it. */
  private val single = sections.size == 1

  /** Each strip with the index of its section, in the drawing's order. */
  private val placed = sections.flatMapIndexed { i, section -> section.strips.map { i to it } }

  fun steps(): List<CuttingStep> =
    (crosscuts() + jointing()).map { CuttingStep(it) } +
      rips() +
      planedAgain() +
      cutToLength() +
      listOfNotNull(labelCheck())

  /** Equal lengths in a row share a stop setting. Sections stay in order, as they are drawn. */
  private fun crosscuts(): List<String> {
    var remaining = planned.piece.size.length
    val cut =
      sections.indices.filter { i ->
        // A section that takes all that is left of the piece is already cut to length.
        (sections[i].length < remaining).also { remaining -= sections[i].length + profile.kerf }
      }
    val runs =
      cut.fold(emptyList<List<Int>>()) { runs, i ->
        val last = runs.lastOrNull()
        if (last != null && sections[last.last()].length == sections[i].length)
          runs.dropLast(1) + listOf(last + i)
        else runs + listOf(listOf(i))
      }
    return runs.mapIndexed { n, run ->
      val length = f.format(sections[run.first()].length)
      val what = if (run.size == 1) length else "${run.size} lengths of $length"
      val end = if (n == 0) "from one end" else "from the same end"
      val which = if (single) "" else ": ${named(run)}"
      val rest =
        if (n == runs.lastIndex && cut.size < sections.size)
          " The rest is ${named(listOf(cut.size))}."
        else ""
      "Crosscut $what $end$which.$rest"
    }
  }

  private fun jointing(): List<String> =
    when (val thickness = planned.piece.size.thickness) {
      is PieceThickness.Rough ->
        if (single) listOf("Joint one edge, and plane to ${planedTo(0)}.")
        else listOf("Joint one edge of each section.") + planing(sections.indices.toList())
      is PieceThickness.Surfaced ->
        planing(sections.indices.filter { thickness.thickness > sections[it].planedTo })
    }

  private fun planing(toPlane: List<Int>): List<String> {
    val settings = toPlane.groupBy { sections[it].planedTo }.values
    return when {
      toPlane.isEmpty() -> emptyList()
      single -> listOf("Plane to ${planedTo(0)}.")
      settings.size == 1 && toPlane.size == sections.size ->
        listOf("Plane each section to ${planedTo(0)}.")
      else -> {
        val each = settings.map { "${named(it)} to ${planedTo(it.first())}" }
        listOf("Plane ${joinAnd(each, ", and ")}.")
      }
    }
  }

  private fun planedTo(section: Int) = f.formatFine(sections[section].planedTo)

  /** Sections that give as many strips of one width share a step. */
  private fun rips(): List<CuttingStep> {
    val cuts =
      placed
        .groupBy { (i, strip) -> i to strip.rip }
        .map { (cut, alike) -> Triple(cut.first, cut.second, alike.map { it.second.stripId }) }
    return cuts
      .groupBy { (_, rip, ids) -> rip to ids.size }
      .map { (rip, from) ->
        val (width, count) = rip
        val (first, _, ids) = from.first()
        val what = "Rip $count ${if (count == 1) "strip" else "strips"} ${f.formatFine(width)} wide"
        when {
          single -> CuttingStep("$what: ${letters(ids)}.")
          from.size == 1 -> CuttingStep("$what from ${named(listOf(first))}: ${letters(ids)}.")
          else ->
            CuttingStep(
              "$what from each of ${named(from.map { it.first })}:",
              from.map { (i, _, ids) -> underSection(i, ids) },
            )
        }
      }
  }

  /** For the strips thinner than their section, which is planed to its thickest. */
  private fun planedAgain(): List<CuttingStep> =
    placed
      .filter { (i, strip) -> strip.thickness < sections[i].planedTo }
      .groupBy { it.second.thickness }
      .map { (thickness, thin) -> toStrips("Plane", thin, "to ${f.formatFine(thickness)} thick") }

  /** For the strips shorter than their section. */
  private fun cutToLength(): List<CuttingStep> =
    placed
      .filter { (i, strip) -> lengths.getValue(strip.stripId) < sections[i].length }
      .groupBy { lengths.getValue(it.second.stripId) }
      .map { (length, short) -> toStrips("Cut", short, "to ${f.format(length)} long") }

  private fun toStrips(
    verb: String,
    strips: List<Pair<Int, PlacedStrip>>,
    size: String,
  ): CuttingStep {
    val from = strips.groupBy({ it.first }, { it.second.stripId })
    val (first, ids) = from.entries.first()
    return when {
      single -> CuttingStep("$verb ${byLetter(ids)} $size.")
      from.size == 1 -> CuttingStep("$verb ${byLetter(ids)}, from ${named(listOf(first))}, $size.")
      else ->
        CuttingStep("$verb these strips $size:", from.map { (i, ids) -> underSection(i, ids) })
    }
  }

  /** The app can't know where on the board its label is, so it may have gone with a section. */
  private fun labelCheck(): CuttingStep? {
    val piece = planned.piece
    if (leftovers(piece.size, sections, profile).end == null) return null
    return CuttingStep(
      "Check that ${piece.label} is still on the piece left over. Pencil it on again if your " +
        "mark was on a part you cut off.",
    )
  }

  private fun underSection(i: Int, ids: List<Int>) = "Section ${i + 1}: ${letters(ids)}"
}

private fun letters(ids: List<Int>) = joinAnd(ids.map(::stripLetters))

/** `section 3`, `sections 1 and 2`, or `sections 1 to 4`, from indices in order. */
private fun named(indices: List<Int>): String {
  val numbers = indices.map { it + 1 }
  val inARow = numbers.last() - numbers.first() == numbers.size - 1
  return when {
    numbers.size == 1 -> "section ${numbers.single()}"
    inARow && numbers.size >= SECTION_RANGE -> "sections ${numbers.first()} to ${numbers.last()}"
    else -> "sections ${joinAnd(numbers.map { "$it" })}"
  }
}

/** `strip B`, or `strips B and C`. */
internal fun byLetter(stripIds: List<Int>): String {
  val word = if (stripIds.size == 1) "strip" else "strips"
  return "$word ${letters(stripIds)}"
}

/** The sizes of what is left, the end first; null when nothing is. */
fun leavesText(leftovers: Leftovers, f: UnitFormatter): String? {
  val sizes = (listOf(leftovers.end) + leftovers.edges).filterNotNull().map { it.text(f) }
  return if (sizes.isEmpty()) null else "Leaves ${joinAnd(sizes, ", and ")}"
}

/** Far enough under the sections' sizes that the whole length's label has a row of its own. */
private const val LENGTH_DROP = 4 * DIMENSION_GAP

/**
 * The piece's wide face, its length across. Sections are cut from the left, so they read in their
 * order, and the end left over is at the right, where the board still has the full width that is
 * measured beside it. It carries the piece's label, which that end keeps; nothing says where the
 * label is pencilled, because the app can't know. A strip's box carries the letter of its id in
 * [strips]; the leftovers are hatched, and the wood lost to the jointer and off the ends of short
 * strips is outlined but not filled, so that every section is as wide as the board.
 *
 * Across the board everything is in proportion, and stretched when a strip is too narrow for its
 * number ([Across]). Along it, only the order of the ends and cuts matters at the saw, so long
 * stretches are shortened and marked as broken ([Along]), and the whole of a long piece shows at
 * once. The measurements give the true sizes.
 */
fun cuttingDiagram(
  planned: PlannedPiece,
  strips: List<StripNeed>,
  woods: Woods,
  profile: ShopProfile,
  f: UnitFormatter,
): Diagram {
  val size = planned.piece.size
  val name = planned.piece.label.toString()
  val numbered = planned.sections.size > 1
  val lengths = strips.associate { it.id to it.length }
  val spans = sectionSpans(planned, profile.kerf)
  val along = Along(spans, endsInside(planned, spans, lengths), size.length, profile.kerf)
  val narrowest = planned.sections.flatMap { it.strips }.minOf { it.rip }
  // The label's row, then the one that numbers the sections.
  val top = MARGIN + LABEL_HEIGHT + if (numbered) NUMBER_ROW else 0.0
  val across = Across(top, narrowest, profile.kerf)
  val face = Face(planned, along, across, lengths, woods, profile)
  val bottom = across.at(size.width)
  val right = along.at(size.length)
  val sizesY = bottom + DIMENSION_GAP
  val wholeY = sizesY + LENGTH_DROP
  val widthX = right + DIMENSION_GAP
  val elements = mutableListOf<DiagramElement>()
  fun text(x: Double, y: Double, text: String) {
    elements += DiagramElement.Text(x, y, text)
  }
  fun measure(from: Length, to: Length, y: Double, label: String) {
    // Each under its own line, or the whole length would read as one of the row above it.
    elements += DiagramElement.Dimension(along.at(from), y, along.at(to), y, label, true)
  }
  // Over the numbers, so it also says what they count.
  val title =
    if (numbered) "$name, sections 1 ${if (spans.size == 2) "and" else "to"} ${spans.size}"
    else name
  text(MARGIN, MARGIN + LABEL_HEIGHT / 2, title)
  for ((i, span) in spans.withIndex()) {
    if (numbered) text(along.at(span.start), top - LABEL_HEIGHT / 2, "${i + 1}")
    elements += face.section(i, span)
    if (span.end < size.length) {
      val cut = along.at(minOf(span.end + profile.kerf / 2, size.length))
      elements += DiagramElement.Line(cut, top, cut, bottom, dashed = true)
    }
    measure(span.start, span.end, sizesY, f.format(span.end - span.start))
  }
  elements += face.end(spans.last().end + profile.kerf, name)
  face.leftovers.end?.let {
    measure(size.length - it.length, size.length, sizesY, "${f.format(it.length)} left")
  }
  along.breaks.forEach { elements += BreakMark(it, top).lines(top, bottom) }
  measure(Length.ZERO, size.length, wholeY, "${f.format(size.length)} in all")
  elements += DiagramElement.Dimension(widthX, top, widthX, bottom, f.format(size.width))
  return Diagram(widthX + MARGIN, wholeY + MARGIN, elements)
}

/** From the piece's name down to the sections' numbers: a label's height and the room round it. */
private const val NUMBER_ROW = 1.3

/**
 * Where a section starts and ends along the board, from the end it is cut from, and whether its
 * letters go left of its break, which is where the nearer margin is.
 */
private class Span(val start: Length, val end: Length, val lettersLeft: Boolean)

private fun sectionSpans(planned: PlannedPiece, kerf: Length): List<Span> {
  var start = Length.ZERO
  return planned.sections.mapIndexed { i, section ->
    val end = start + section.length
    val further = planned.sections.lastIndex - i
    // A middle section, or the only one, goes by its place on the board.
    val left = if (i == further) start < planned.piece.size.length - end else i < further
    Span(start, end, left).also { start = end + kerf }
  }
}

/** For each section, where the strips shorter than it end along the board, in order. */
private fun endsInside(
  planned: PlannedPiece,
  spans: List<Span>,
  lengths: Map<Int, Length>,
): List<List<Length>> =
  planned.sections.zip(spans) { section, span ->
    section.strips
      .map { span.start + lengths.getValue(it.stripId) }
      .filter { it < span.end }
      .distinct()
      .sorted()
  }

/** About how long a board is drawn at most, so that the whole of it shows beside a design. */
private const val ROOM = 16.25

/** A stretch is never drawn shorter than this unless it is: room for two letters by a break. */
private const val SHORTEST_BROKEN = 3.0

/** The share of a section on the side of its break without the letters. */
private const val NARROWER_SIDE = 0.4

/**
 * How much of each doubling of a stretch still shows, at [SHORTEST_BROKEN] and per inch over it.
 */
private const val LEAST_GROWTH = 0.02
private const val GROWTH_PER_INCH = 0.07
private const val MOST_GROWTH = 0.25

/** How often a range is halved to find a drawn length, far past what shows. */
private const val HALVINGS = 50

/**
 * [length] inches as drawn when stretches over [limit] are shortened: a longer one is always drawn
 * longer, by [growth] of the limit for each doubling.
 */
private fun shortened(length: Double, limit: Double, growth: Double): Double =
  if (length <= limit) length else limit * (1 + growth * log2(length / limit))

/** The largest limit from [least] to [most] under which [drawn], which grows with it, is [room]. */
private fun limitFor(least: Double, most: Double, room: Double, drawn: (Double) -> Double): Double {
  var low = least
  var high = maxOf(least, most)
  if (drawn(high) <= room) return high
  repeat(HALVINGS) {
    val middle = (low + high) / 2
    if (drawn(middle) <= room) low = middle else high = middle
  }
  return low
}

/**
 * Where a place along the board is drawn. The sections, the saw cuts between them and what is left
 * of the board are drawn to scale when the board is at most [ROOM] long; otherwise the longest of
 * them are shortened until it is, or as far as [SHORTEST_BROKEN] allows, and the board scrolls.
 *
 * @param inside where strips end within each section. They share out its drawn length in the same
 *   way, so they keep their order.
 */
private class Along(
  spans: List<Span>,
  inside: List<List<Length>>,
  length: Length,
  kerf: Length,
) {
  private class Stretch(
    val from: Length,
    val to: Length,
    val drawnFrom: Double,
    val drawnTo: Double,
  )

  private val stretches: List<Stretch>

  /**
   * Where the break marks' middles are drawn, one in each shortened section or end, a little away
   * from a section's letters.
   */
  val breaks: List<Double>

  init {
    val end = minOf(spans.last().end + kerf, length)
    val edges = (spans.flatMap { listOf(it.start, it.end) } + end + length).distinct()
    val parts = edges.zipWithNext()
    val sizes = parts.map { (from, to) -> (to - from).inches }
    fun growth(limit: Double) =
      (LEAST_GROWTH + GROWTH_PER_INCH * (limit - SHORTEST_BROKEN)).coerceAtMost(MOST_GROWTH)
    val limit =
      limitFor(SHORTEST_BROKEN, length.inches, ROOM) { limit ->
        sizes.sumOf { shortened(it, limit, growth(limit)) }
      }
    val sections = spans.zip(inside).associateBy { (span, _) -> span.start }
    val all = mutableListOf<Stretch>()
    val marks = mutableListOf<Double>()
    var x = MARGIN
    for ((part, size) in parts.zip(sizes)) {
      val (from, to) = part
      val drawn = shortened(size, limit, growth(limit))
      val within = shareOut(listOf(from) + sections[from]?.second.orEmpty() + to, x, drawn)
      if (drawn < size) {
        // Past the ends of the shorter strips where it can be, so that they stay whole.
        val broken = within.reversed().maxBy { it.to - it.from }
        val share =
          when (sections[from]?.first?.lettersLeft) {
            true -> 1 - NARROWER_SIDE
            false -> NARROWER_SIDE
            null -> 1.0 / 2
          }
        marks += broken.drawnFrom + (broken.drawnTo - broken.drawnFrom) * share
      }
      all += within
      x += drawn
    }
    stretches = all
    breaks = marks
  }

  private fun shareOut(places: List<Length>, start: Double, drawn: Double): List<Stretch> {
    val sizes = places.zipWithNext { from, to -> (to - from).inches }
    val limit =
      limitFor(0.0, sizes.max(), drawn) { limit ->
        sizes.sumOf { shortened(it, limit, MOST_GROWTH) }
      }
    var x = start
    return sizes.mapIndexed { i, size ->
      val from = x
      // The last one ends where its part does, whatever the sums were rounded to.
      x = if (i == sizes.lastIndex) start + drawn else x + shortened(size, limit, MOST_GROWTH)
      Stretch(places[i], places[i + 1], from, x)
    }
  }

  fun at(place: Length): Double {
    val s = stretches.firstOrNull { place <= it.to } ?: stretches.last()
    return s.drawnFrom +
      (place - s.from).inches / (s.to - s.from).inches * (s.drawnTo - s.drawnFrom)
  }
}

/**
 * The height a strip needs to hold its letters. The canvas draws a label 15 dp tall, in the theme's
 * `labelSmall`, and a wide drawing at 15 dp an inch or, to spare a sliver of scrolling, a little
 * under: so an inch, and a tenth to spare.
 */
private const val LETTER_HEIGHT = 1.1

/** From one strip's letters to the next: `LabelPlacer` keeps a fifth of a label between the two. */
private const val LETTER_PITCH = 1.2 * LETTER_HEIGHT

/** The most a board is stretched, so that one of very thin strips isn't drawn absurdly tall. */
private const val MOST_STRETCH = 4.0

/**
 * Where a place across the board is drawn, from its [top] edge. One factor stretches it all,
 * strips, kerfs and offcuts alike, until the [narrowest] strips hold their letters, a [kerf] apart.
 */
private class Across(private val top: Double, narrowest: Length, kerf: Length) {
  private val stretch =
    maxOf(LETTER_HEIGHT / narrowest.inches, LETTER_PITCH / (narrowest + kerf).inches)
      .coerceIn(1.0, MOST_STRETCH)

  fun at(place: Length): Double = top + place.inches * stretch
}

/** Half the width of the gap in a break, and how far its edges lean either way. */
private const val BREAK_GAP = 0.15
private const val BREAK_LEAN = 0.12

/** The height of one slope of a break's zigzag, short enough that a narrow strip shows it. */
private const val BREAK_SLOPE = 0.5

/** The break mark with its middle at [x] on a board whose edge is at [board]: two zigzag edges. */
private class BreakMark(val x: Double, private val board: Double) {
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

/** The boxes on a piece's face, each placed by how far it is along the board and across it. */
private class Face(
  private val planned: PlannedPiece,
  private val along: Along,
  private val across: Across,
  private val lengths: Map<Int, Length>,
  woods: Woods,
  private val profile: ShopProfile,
) {
  private val size = planned.piece.size
  private val fill = woods.byId(planned.piece.woodId)?.raw?.base

  // A rough board's allowance comes off the edge that is jointed.
  private val jointed = size.width - size.usable(profile).width
  private val breaks = along.breaks.map { BreakMark(it, across.at(Length.ZERO)) }

  val leftovers = leftovers(size, planned.sections, profile)

  /**
   * Section [i] at [span]: the jointed edge, its strips, then its edge offcut beyond the last rip.
   * A letter with no room is written outside the board, and its leader comes in from the margin
   * nearer to the side of the break the letter is on. So with two sections it comes from the
   * strip's own end of the board and crosses no other strip. It may cross one when the strip's
   * section is between two others, or when the strip is too short to be split and lies past the
   * middle of the drawing.
   */
  fun section(i: Int, span: Span): List<DiagramElement> {
    val section = planned.sections[i]
    val length = span.end - span.start
    val elements = waste(span.start, Length.ZERO, length, jointed).toMutableList()
    var bottom = jointed
    var y = jointed
    for (strip in section.strips) {
      val cut = lengths.getValue(strip.stripId)
      elements += box(span.start, y, cut, strip.rip, stripLetters(strip.stripId), span.lettersLeft)
      elements += waste(span.start + cut, y, length - cut, strip.rip)
      bottom = y + strip.rip
      y = bottom + profile.kerf
    }
    val edge = leftovers.edges[i]
    elements +=
      if (edge != null) box(span.start, y, length, edge.width, hatched = true)
      else waste(span.start, bottom, length, size.width - bottom)
    return elements
  }

  /** What is left of the board from [start] on, named [name]; too small a bit is waste. */
  fun end(start: Length, name: String): List<DiagramElement> {
    val end = leftovers.end
    return if (end != null) box(start, Length.ZERO, end.length, size.width, name, hatched = true)
    else waste(start, Length.ZERO, size.length - start, size.width)
  }

  private fun waste(x: Length, y: Length, w: Length, h: Length): List<DiagramElement> =
    if (w > Length.ZERO && h > Length.ZERO) box(x, y, w, h, fill = null) else emptyList()

  /** A box, or its sides from the left when breaks split it, with [label] on one of them. */
  private fun box(
    x: Length,
    y: Length,
    w: Length,
    h: Length,
    label: String? = null,
    labelLeft: Boolean = true,
    hatched: Boolean = false,
    fill: Rgb? = this.fill,
  ): List<DiagramElement> {
    val left = along.at(x)
    val right = along.at(x + w)
    val top = across.at(y)
    val bottom = across.at(y + h)
    val split = breaks.filter { it.x > left && it.x < right }
    if (split.isEmpty()) {
      return listOf(DiagramElement.Box(left, top, right - left, bottom - top, fill, label, hatched))
    }
    val starts =
      listOf(listOf(left to top, left to bottom)) + split.map { it.rightEdge(top, bottom) }
    val ends =
      split.map { it.leftEdge(top, bottom) } + listOf(listOf(right to top, right to bottom))
    return starts.zip(ends).mapIndexed { i, (start, end) ->
      val lettered = i == if (labelLeft) 0 else split.size
      DiagramElement.Polygon(end + start.reversed(), fill, label.takeIf { lettered }, hatched)
    }
  }
}
