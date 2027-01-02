package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.units.Length

/** The best way to cut [amount] from a board. */
internal class BoardCuts(val amount: Int, val score: LayoutScore, val sections: Sections)

/**
 * Sections of one board, [last] and those [before] it. [along] is the length they take, each with
 * the kerf after it, and [thicknesses] what their strips are planed to, a bit for each.
 */
internal class Sections(
  val score: LayoutScore,
  val along: Length,
  val thicknesses: Long,
  val last: SectionChoice?,
  val before: Sections?,
) {
  fun and(choice: SectionChoice, adds: LayoutScore) =
    Sections(
      score + adds,
      along + choice.length + choice.kerf,
      thicknesses or choice.thicknesses,
      choice,
      this,
    )

  /** The sections with their strips taken from those [left] of each kind. */
  fun take(left: List<MutableList<StripNeed>>): List<PlanSection> =
    generateSequence(this) { it.before }.mapNotNull { it.last }.map { it.section(left) }.toList()
}

/** How many choices of a section are looked at in about the time of a step. */
private const val LOOKS_PER_STEP = 4

/** How many amounts are gone through, with nothing found for them, in the time of a step. */
private const val AMOUNTS_PER_STEP = 16

/** How many choices are checked for having only strips that are wanted in the time of a step. */
private const val CHECKS_PER_STEP = 64

/** How many ways to cut an amount another one is compared with in the time of a step. */
private const val COMPARED_PER_STEP = 4

private val NO_SECTIONS = Sections(LayoutScore.uncut(0), Length.ZERO, 0, null, null)

/**
 * Finds the best way to cut each amount of strips from a single board.
 *
 * @param canBeBest whether a board with this score, for this amount, can be part of the best
 *   layout.
 */
internal class BoardCutter(
  private val amounts: Amounts,
  private val choices: SectionChoices,
  private val kerf: Length,
  private val rules: LeftoverRules,
  private val steps: Steps,
  private val canBeBest: (LayoutScore, Int) -> Boolean,
) {
  /** The best way to cut each amount from [board] that can be part of the best layout. */
  fun cutsOf(board: Board): List<BoardCuts> {
    val size = board.size
    val best = arrayOfNulls<BoardCuts>(amounts.size)
    val thicknesses = choices.thicknesses.filter { it <= board.usable.thickness }
    val worthIt = choices.byLongest.map { worthTrying(it, board, thicknesses.last()) }
    // Offcuts count as thick as the thickest section, so that is settled first.
    for (thickest in thicknesses) {
      val sections = sectionsOf(board, worthIt, thickest)
      for ((amount, cuts) in sections.withIndex().drop(1)) {
        for (cut in cuts.filter { it.thicknesses and choices.bitOf(thickest) != 0L }) {
          val settings = planerSettings(size, choices.thicknessesIn(cut.thicknesses))
          val score = rules.piece(size, cut.along, settings) + cut.score
          val old = best[amount]
          if (old == null || BEST_LAYOUT_FIRST.compare(score, old.score) < 0) {
            best[amount] = BoardCuts(amount, score, cut)
          }
        }
      }
    }
    return best.filterNotNull().filter { canBeBest(it.score, it.amount) }
  }

  /**
   * For each amount, the best ways to cut it from [board] in sections planed to [thickest] or less.
   * There may be several, as the board's score depends on the length they take and on all their
   * thicknesses as well. The first strip's section is chosen first, and it is the longest, so that
   * no set of sections comes twice. It is empty when no section is as thick as [thickest].
   */
  private fun sectionsOf(
    board: Board,
    worthIt: List<List<SectionChoice>>,
    thickest: Length,
  ): List<List<Sections>> {
    val fitting = worthIt.map { fitting(it, board, thickest) }
    if (fitting.none { some -> some.any { it.first.planedTo == thickest } }) return emptyList()
    val top = choices.bitOf(thickest)
    val table = ArrayList<List<Sections>>(amounts.size)
    table += listOf(NO_SECTIONS)
    steps.take(amounts.size / AMOUNTS_PER_STEP)
    // By themselves, as going through these takes longer than everything else.
    val wanted = fitting.map { some ->
      LongArray(some.size) { amounts.packed(some[it].first.amount) }
    }
    var checks = 0
    for (amount in 1 until amounts.size) {
      val best = mutableListOf<Sections>()
      val some = fitting[amounts.longest(amount)]
      checks += some.size
      steps.take(checks / CHECKS_PER_STEP)
      checks %= CHECKS_PER_STEP
      val packed = wanted[amounts.longest(amount)]
      val all = amounts.packed(amount)
      for (i in packed.indices) {
        if (amounts.hasPacked(all, packed[i])) {
          if (steps.gone) break
          val (choice, score) = some[i]
          for (before in table[amount - choice.amount]) {
            best.keepWith(before, choice, score, board, amount, top)
          }
        }
      }
      table += best
    }
    return table
  }

  /**
   * Those of [some] that the board has room for and that could be part of the best layout if what
   * is beside them were kept, and as thick as [atMost]. This settles most of them at once, for
   * every thickness the offcuts may count as.
   */
  private fun worthTrying(
    some: List<SectionChoice>,
    board: Board,
    atMost: Length,
  ): List<SectionChoice> {
    if (steps.gone) return emptyList()
    steps.take(some.size / LOOKS_PER_STEP)
    val usable = board.usable
    return some.filter {
      it.planedTo <= atMost &&
        it.across <= usable.width &&
        it.length <= usable.length &&
        canBeBest(atBest(board, withAllBesideKept(it, usable.width, atMost)), it.amount)
    }
  }

  private fun withAllBesideKept(choice: SectionChoice, wide: Length, atMost: Length): Sections {
    val kept = Volume.of(atMost, wide - choice.across, choice.length)
    return NO_SECTIONS.and(choice, LayoutScore.uncut(0).copy(woodUsed = Volume.ZERO - kept))
  }

  /** Those of [some] that are still worth trying with their real offcuts, with their scores. */
  private fun fitting(
    some: List<SectionChoice>,
    board: Board,
    thickest: Length,
  ): List<Pair<SectionChoice, LayoutScore>> {
    val usable = board.usable
    if (steps.gone) return emptyList()
    val thinEnough = some.filter { it.planedTo <= thickest }
    steps.take(thinEnough.size)
    return thinEnough
      .map {
        val edge = it.edge(usable.width)
        NO_SECTIONS.and(it, rules.section(edge, thickest, it.planedAgain)) to it
      }
      .filter { (section, choice) -> canBeBest(atBest(board, section), choice.amount) }
      .groupBy { (_, choice) -> choice.amount }
      .values
      .flatMap { same ->
        buildList { for ((section, _) in same) keep(section, choices.bitOf(thickest)) }
      }
      .map { checkNotNull(it.last) to it.score }
  }

  /**
   * A score no worse than that of any cut of [board] that has these [sections]. The end left over
   * may be the largest leftover, but the board's size isn't counted here either, and that comes
   * first.
   */
  private fun atBest(board: Board, sections: Sections): LayoutScore {
    val size = board.size
    val taken = minOf(sections.along, size.length)
    val wood = Volume.of(rules.stockThickness(size), size.width, taken)
    val score = sections.score
    return score.copy(woodUsed = score.woodUsed + wood, pieces = score.pieces + 1)
  }

  /** Adds the sections [before] with one more, for [amount], if the board has room for it. */
  private fun MutableList<Sections>.keepWith(
    before: Sections,
    choice: SectionChoice,
    score: LayoutScore,
    board: Board,
    amount: Int,
    thickest: Long,
  ) {
    if (before.along + choice.length > board.usable.length) return
    steps.take(1 + size / COMPARED_PER_STEP)
    val sections = before.and(choice, score)
    if (canBeBest(atBest(board, sections), amount)) keep(sections, thickest)
  }

  /**
   * Adds [new] unless one here does as well whatever is added to both, and drops those it beats.
   */
  private fun MutableList<Sections>.keep(new: Sections, thickest: Long) {
    if (any { it.doesAsWellAs(new, thickest) }) return
    removeAll { new.doesAsWellAs(it, thickest) }
    add(new)
  }

  /**
   * Whether these sections are no worse than [o] for the same strips, whatever other sections join
   * them. They may be shorter: that leaves a longer end, which is worth no less. Each thickness
   * that [o] doesn't have may be one more to set the planer to. And if [o] has a strip as thick as
   * the offcuts count, these must have one.
   */
  private fun Sections.doesAsWellAs(o: Sections, thickest: Long): Boolean {
    if (along > o.along || (o.thicknesses and thickest != 0L && thicknesses and thickest == 0L)) {
      return false
    }
    val more = (thicknesses and o.thicknesses.inv()).countOneBits()
    val worst = if (more == 0) score else score.copy(planerSettings = score.planerSettings + more)
    return BEST_LAYOUT_FIRST.compare(worst, o.score) <= 0
  }
}
