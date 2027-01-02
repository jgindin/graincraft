package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile

/**
 * How much searching a wood may take, except for [table], which all the woods of a board share.
 *
 * @property amounts the most numbers of strips, size by size, that [LayoutTable] is tried for.
 * @property table its steps.
 * @property all the steps to try every layout in, one by one.
 * @property pairs the steps for two pieces at a time, each two of them at most [each].
 */
internal data class SearchBudget(
  val amounts: Int,
  val table: Int,
  val all: Int,
  val pairs: Int,
  val each: Int,
)

/**
 * The same for every board and every screen, so that they agree about a design.
 *
 * Measured with made-up racks, it finds the best layout there is for every example design from up
 * to 500 pieces, and for 16 strips of up to five sizes from 5 boards. With more strips, sizes or
 * pieces it may settle for less. An ordinary plan takes a few milliseconds on a desktop, and none
 * more than about half a second.
 */
internal val BUDGET =
  SearchBudget(amounts = 5_000, table = 1_250_000, all = 4_000, pairs = 60_000, each = 1_000)

/** A wood's layout, and whether no other is better by [BEST_LAYOUT_FIRST]. */
internal class FoundLayout(val layout: Layout, val exhaustive: Boolean)

/**
 * The best layout of one wood's [strips] that the search finds, never worse than the greedy one it
 * starts from. First every two pieces have their strips laid out afresh, with those placed nowhere,
 * until no two can do better: that moves and swaps strips between them, and changes one piece for
 * another. Then [LayoutTable] finds the best layout there is when the strips are of few sizes, and
 * [LayoutSearch] when there are few layouts.
 *
 * @param strips those some board fits, in [LONGEST_FIRST] order.
 * @param boards those that fit a strip, by label.
 * @param table the steps left for the table.
 * @param checkStopped called now and then, and may throw to give up.
 */
internal fun bestLayout(
  strips: List<StripNeed>,
  boards: List<Board>,
  profile: ShopProfile,
  budget: SearchBudget,
  table: Steps,
  checkStopped: () -> Unit,
): FoundLayout {
  val improver = LayoutImprover(strips, boards, profile)
  // The better the layout is already, the more the other two can pass over.
  improver.improvePairs(Steps(budget.pairs, checkStopped), budget.each)
  val exhaustive =
    (amountsOf(strips) <= budget.amounts && improver.fillTable(table)) ||
      improver.improve(boards, Steps(budget.all, checkStopped))
  return FoundLayout(improver.layout, exhaustive)
}

private class LayoutImprover(
  private val strips: List<StripNeed>,
  private val boards: List<Board>,
  private val profile: ShopProfile,
) {
  private val rules = LeftoverRules(profile)

  /** The best so far. */
  var layout = greedyLayout(strips, boards, profile.kerf)
    private set

  /** Finds the best layout of them all, unless [steps] run out; whether it did. */
  fun fillTable(steps: Steps): Boolean {
    val now = score(layout.cuts.entries) + LayoutScore.uncut(layout.unplaced.size)
    val table = LayoutTable(strips, boards, profile.kerf, rules, now)
    return table.run(steps).also { table.best?.let { layout = it } }
  }

  fun improvePairs(steps: Steps, each: Int) {
    do {
      val before = layout
      for (pair in pairs()) {
        if (steps.gone) return
        steps.share(each) { improve(pair, it) }
      }
    } while (layout !== before)
  }

  /**
   * Every two boards that are cut, then every one with every one that isn't. Of uncut boards of one
   * size, the first stands for all. The layout changes on the way, but not which pairs are tried.
   */
  private fun pairs(): Sequence<List<Board>> {
    val (cut, others) = boards.partition { it in layout.cuts }
    val uncut = others.distinctBy { it.size }.asSequence()
    return cut.asSequence().flatMapIndexed { i, a -> cut.drop(i + 1).map { listOf(a, it) } } +
      uncut.flatMap { b -> cut.map { a -> listOf(a, b) } }
  }

  /** Lays out afresh what [some] boards give; whether every way to was tried. */
  fun improve(some: List<Board>, steps: Steps): Boolean {
    // What every pair costs, however little there is to search in it.
    steps.take(layout.cuts.size)
    val (redone, kept) = layout.cuts.entries.partition { it.key in some }
    val ids = redone.flatMap { (_, sections) -> sections.flatMap { it.strips } }.map { it.stripId }
    val loose = (ids + layout.unplaced.map { it.id }).toSet()
    val toPlace = strips.filter { it.id in loose }
    // A board too small for all of them leaves the others to do what they do without it.
    if (some !== boards && some.any { b -> toPlace.none { it.fits(b.usable) } }) return true
    val rest = score(kept)
    val now = rest + score(redone) + LayoutScore.uncut(layout.unplaced.size)
    val search = LayoutSearch(toPlace, some, profile.kerf, rules, rest, now)
    val exhaustive = search.run(steps)
    search.best?.let {
      layout = Layout(kept.associate { (b, s) -> b to s } + it.cuts, it.unplaced)
    }
    return exhaustive
  }

  private fun score(cuts: Collection<Map.Entry<Board, List<PlanSection>>>) =
    cuts.fold(LayoutScore.uncut(0)) { sum, (board, sections) ->
      sum + rules.score(board.size, sections)
    }
}
