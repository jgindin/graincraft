package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile

/**
 * How many steps one wood's search may take: [all] to try every layout of its strips, then [pairs]
 * for two pieces at a time, each two of them at most [each].
 */
internal data class SearchBudget(val all: Int, val pairs: Int, val each: Int)

/**
 * The same for every board and every screen, so that they agree about a design. On a desktop it
 * plans 50 designs from 500 pieces in about 0.3 seconds. It uses up under 0.5% more wood than a
 * search a hundred times as long does when the rack has up to 30 pieces.
 */
internal val BUDGET = SearchBudget(all = 4_000, pairs = 8_000, each = 400)

/** A wood's layout, and whether no other is better by [BEST_LAYOUT_FIRST]. */
internal class FoundLayout(val layout: Layout, val exhaustive: Boolean)

/**
 * The best layout of one wood's [strips] that the search finds, never worse than the greedy one it
 * starts from. Every layout is tried when there are few enough. Otherwise every two pieces have
 * their strips laid out afresh, with those placed nowhere, until no two can do better: that moves
 * and swaps strips between them, and changes one piece for another.
 *
 * @param strips those some board fits, in [LONGEST_FIRST] order.
 * @param boards those that fit a strip, by label.
 */
internal fun bestLayout(
  strips: List<StripNeed>,
  boards: List<Board>,
  profile: ShopProfile,
  budget: SearchBudget,
): FoundLayout {
  val improver = LayoutImprover(strips, boards, profile)
  val exhaustive = improver.improve(boards, Steps(budget.all))
  if (!exhaustive) improver.improvePairs(Steps(budget.pairs), budget.each)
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
    val uncut = others.distinctBy { it.piece.size }.asSequence()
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

  private fun score(cuts: List<Map.Entry<Board, List<PlanSection>>>) =
    cuts.fold(LayoutScore.uncut(0)) { sum, (board, sections) ->
      sum + rules.score(board.piece, sections)
    }
}
