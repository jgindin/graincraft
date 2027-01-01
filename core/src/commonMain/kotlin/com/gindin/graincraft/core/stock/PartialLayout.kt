package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.units.Length

/** The layout that a [LayoutSearch] is at, which grows and shrinks a strip at a time. */
internal class PartialLayout(private val kerf: Length, private val rules: LeftoverRules) {
  /** Every section, in the order they were started. */
  val sections = mutableListOf<OpenSection>()

  /** The boards that have a section. */
  val cut = mutableListOf<StockBoard>()
  val unplaced = mutableListOf<StripNeed>()

  fun cuts(): Map<Board, List<PlanSection>> = cut.associate { on ->
    on.board to on.sections.map { PlanSection(sections[it].length, sections[it].strips) }
  }

  /** Whether a section from [from] on is just like section [s], so that only one need be tried. */
  fun hasTwin(s: Int, from: Int) = (from until s).any { sections[it].isLike(sections[s]) }

  /** Does [then] with [section] as number [s], a new one or not, and puts everything back. */
  inline fun with(s: Int, section: OpenSection, then: () -> Unit) {
    val on = section.on
    val before = sections.getOrNull(s)
    val estimate = on.estimate
    if (before == null) {
      if (on.isUncut) cut += on
      sections += section
      on.sections += s
      on.along += section.length + kerf
    } else sections[s] = section
    on.estimate = estimate(on)
    then()
    on.estimate = estimate
    if (before == null) {
      on.along -= section.length + kerf
      on.sections.removeLast()
      sections.removeLast()
      if (on.isUncut) cut.removeLast()
    } else sections[s] = before
  }

  /** What [on] scores with its edge offcuts as thick as they could be, so they count the most. */
  private fun estimate(on: StockBoard): Estimate {
    val size = on.board.size
    val cuts = on.sections.map { sections[it] }
    val edges = cuts.map { edgeLeft(on.thickest, on.board.usable.width - it.across, it.length) }
    val settings = planerSettings(size, cuts.flatMap { s -> s.strips.map { it.thickness } })
    val score =
      cuts.zip(edges).fold(rules.piece(size, on.along, settings)) { sum, (section, edge) ->
        sum + rules.section(edge, on.thickest, section.planedAgain)
      }
    // A thin strip may come out of what is too small to be a leftover, so here nothing is left out.
    val end = Volume.of(on.stock, size.width, notNegative(size.length - on.along))
    val left =
      cuts.fold(end) { sum, section ->
        val beside = notNegative(on.board.usable.width - section.across)
        sum + Volume.of(on.thickest, beside, section.length)
      }
    return Estimate(score, on.volume - left)
  }
}

private fun notNegative(length: Length) = maxOf(length, Length.ZERO)

/** The best a board can score, and the wood it uses up had all its leftovers been kept. */
internal class Estimate(val score: LayoutScore, val woodNeeded: Volume)

/**
 * A board in the search.
 *
 * @property index its place among them.
 * @property twin the last one before it of the same size.
 * @property stock how thick it counts, as [LeftoverRules.stockThickness] says.
 * @property thickest the most that a section of it could be planed to, by the strips that fit it.
 */
internal class StockBoard(
  val board: Board,
  val index: Int,
  val twin: StockBoard?,
  val thickest: Length,
  val stock: Length,
) {
  val volume = Volume.of(stock, board.size.width, board.size.length)

  /** Its sections, by their place among all of them. */
  val sections = mutableListOf<Int>()

  /** The length of its sections, each with the kerf after it. */
  var along = Length.ZERO
  var estimate: Estimate? = null

  val isUncut: Boolean
    get() = sections.isEmpty()

  fun hasRoomFor(length: Length) = along + length <= board.usable.length

  /** Whether a board from place [from] on is just like this one, so that only it need be tried. */
  fun hasTwin(from: Int) = twin?.let { isUncut && it.isUncut && it.index >= from } == true
}

/** A section so far. [across] is the width of its strips, each with the kerf after it. */
internal class OpenSection(
  val on: StockBoard,
  val length: Length,
  val strips: List<PlacedStrip> = emptyList(),
  val across: Length = Length.ZERO,
  val planedTo: Length = Length.ZERO,
) {
  val planedAgain = strips.count { it.thickness < planedTo }

  fun holds(way: Way) =
    way.thickness <= on.board.usable.thickness && across + way.rip <= on.board.usable.width

  fun with(id: Int, way: Way, kerf: Length) =
    OpenSection(
      on,
      length,
      strips + PlacedStrip(id, way.thickness, way.rip),
      across + way.rip + kerf,
      maxOf(planedTo, way.thickness),
    )

  /** Whether any strip does as well in [o], now and with others to come. */
  fun isLike(o: OpenSection) =
    on == o.on &&
      length == o.length &&
      across == o.across &&
      planedTo == o.planedTo &&
      planedAgain == o.planedAgain &&
      strips.size == o.strips.size
}
