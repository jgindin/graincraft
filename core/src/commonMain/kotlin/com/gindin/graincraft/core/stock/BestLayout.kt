package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile

/**
 * How much searching a wood may take, except for [table] and [longer], which all the woods of a
 * board share.
 *
 * @property amounts the most numbers of strips, size by size, that [LayoutTable] is tried for.
 * @property table its steps.
 * @property all the steps to try every layout in, one by one.
 * @property pairs the steps for two pieces at a time, each two of them at most [each].
 * @property longer the steps for going on with the woods whose layout isn't known to be the best by
 *   then, each few pieces that are laid out afresh together at most [group].
 */
internal data class SearchBudget(
  val amounts: Int,
  val table: Int,
  val all: Int,
  val pairs: Int,
  val each: Int,
  val longer: Int = 0,
  val group: Int = 0,
)

/**
 * A few milliseconds on a desktop for an ordinary board, and at most about half a second. It finds
 * the best layout there is for nearly every board, and for the others it may settle for less.
 */
internal val QUICK =
  SearchBudget(amounts = 5_000, table = 1_250_000, all = 4_000, pairs = 60_000, each = 1_000)

/**
 * Some seconds more, for those others. It comes within half a percent of the best plan known for
 * every board measured, and five times the steps gain no more than that.
 */
internal val LONG = QUICK.copy(longer = 20_000_000, group = 2_000_000)

/** How much further the longer search goes than the quick one in what both do. */
private const val FURTHER = 10

/** The most cut pieces that are laid out afresh together. */
private const val MOST_TOGETHER = 4

/**
 * Looks for the best layout of one wood's [strips]. It starts from the greedy one and only gets
 * better.
 *
 * @param strips those some board fits, in [LONGEST_FIRST] order.
 * @param boards those that fit a strip, by label.
 */
internal class WoodSearch(
  private val strips: List<StripNeed>,
  private val boards: List<Board>,
  private val profile: ShopProfile,
) {
  private val rules = LeftoverRules(profile)

  /** The best so far. */
  var layout = greedyLayout(strips, boards, profile.kerf)
    private set

  /** Whether no other is better, by [BEST_LAYOUT_FIRST]. */
  var exhaustive = false
    private set

  /**
   * First every two pieces have their strips laid out afresh, with those placed nowhere, until no
   * two can do better: that moves and swaps strips between them, and changes one piece for another.
   * Then [LayoutTable] finds the best layout there is when the strips are of few sizes, and
   * [LayoutSearch] when there are few layouts.
   *
   * @param table the steps left for the table.
   */
  fun quick(budget: SearchBudget, table: Steps, watch: PlanWatch) {
    // The better the layout is already, the more the other two can pass over.
    improvePairs(Steps(budget.pairs, watch), budget.each)
    exhaustive =
      (amountsOf(strips) <= budget.amounts && fillTable(strips, emptySet(), table)) ||
        improve(boards, Steps(budget.all, watch))
  }

  /**
   * Goes on from there. Two pieces at a time get further first, as the quick search may have run
   * out of steps before it came to the better boards of a large rack. Then the strips of one cut
   * piece, of every two, three and four are laid out afresh by the table, on those pieces and all
   * that aren't cut. However many strips a wood has, the table has few of them at a time, and it
   * can still change several pieces for others at once.
   *
   * Against a layout that good, the table for all strips may finish where it didn't before. What
   * steps are left then go to more strips at a time.
   */
  fun longer(budget: SearchBudget, steps: Steps) {
    steps.share(budget.pairs * FURTHER) { improvePairs(it, budget.each) }
    for (most in listOf(budget.amounts, budget.amounts * FURTHER)) {
      improveGroups(most, budget.group, steps)
      if (exhaustive || steps.gone) return
      exhaustive = amountsOf(strips) <= most && fillTable(strips, emptySet(), steps)
      if (exhaustive) return
    }
  }

  /** @param most the most amounts for the strips of a group, and [each] the most steps for it. */
  private fun improveGroups(most: Int, each: Int, steps: Steps) {
    for (size in 1..MOST_TOGETHER) {
      do {
        val before = layout
        for (group in groupsOf(size, layout.cuts.keys.toList())) {
          if (steps.gone || exhaustive) return
          // A piece may have been changed for another by now.
          if (group.all { it in layout.cuts }) improveGroup(group.toSet(), most, each, steps)
        }
      } while (layout !== before)
    }
  }

  private fun groupsOf(size: Int, from: List<Board>): Sequence<List<Board>> =
    if (size == 0) sequenceOf(emptyList())
    else
      from.indices.asSequence().flatMap { i ->
        groupsOf(size - 1, from.drop(i + 1)).map { listOf(from[i]) + it }
      }

  /**
   * Lays out the strips of a [group] afresh with those placed nowhere, as many of these at a time
   * as the table takes. Strips of the same sizes give the same layout, and so does the group by
   * itself when none can join it, so each is tried once.
   */
  private fun improveGroup(group: Set<Board>, most: Int, each: Int, steps: Steps) {
    // What every group costs, however little there is to search in it.
    steps.take(layout.cuts.size + strips.size)
    val before = layout
    val kept = layout.cuts.keys - group
    val ids = group.flatMap { layout.cuts.getValue(it) }.flatMap { it.strips }.map { it.stripId }
    val freed = ids.toSet().let { some -> strips.filter { it.id in some } }
    if (amountsOf(freed) > most) return
    val tried = mutableSetOf<List<StripNeed>>()
    var waiting = layout.unplaced
    do {
      val joining = waiting.take(roomFor(waiting, freed, most))
      waiting = waiting.drop(maxOf(1, joining.size))
      if (!tried.add(joining.map(::sizeOf))) continue
      val loose = (freed + joining).sortedWith(LONGEST_FIRST)
      val done = steps.share(each) { fillTable(loose, kept, it) }
      if (done && loose.size == strips.size) exhaustive = true
      // With another layout the group is another, which the next round gets to.
    } while (waiting.isNotEmpty() && layout === before)
  }

  /**
   * Finds the best way to cut the [loose] strips from all boards but those [kept] as they are,
   * unless [steps] run out; whether it did.
   */
  private fun fillTable(loose: List<StripNeed>, kept: Set<Board>, steps: Steps): Boolean {
    val (same, redone) = layout.cuts.entries.partition { it.key in kept }
    val ids = loose.map { it.id }.toSet()
    val (open, others) = layout.unplaced.partition { it.id in ids }
    val free = boards.filter { board -> board !in kept && loose.any { it.fits(board.usable) } }
    val now = score(redone) + LayoutScore.uncut(open.size)
    val table = LayoutTable(loose, free, profile.kerf, rules, now)
    val done = table.run(steps)
    table.best?.let { keepIfBetter(same, redone, it, others) }
    return done
  }

  /**
   * Takes [new] for what was [redone]. By itself it is better, but a larger leftover counts for
   * nothing beside a still larger one of the pieces that stay the [same].
   */
  private fun keepIfBetter(
    same: List<Map.Entry<Board, List<PlanSection>>>,
    redone: List<Map.Entry<Board, List<PlanSection>>>,
    new: Layout,
    unplaced: List<StripNeed>,
  ) {
    val rest = score(same) + LayoutScore.uncut(unplaced.size)
    val before = rest + score(redone) + LayoutScore.uncut(layout.unplaced.size - unplaced.size)
    val after = rest + score(new.cuts.entries) + LayoutScore.uncut(new.unplaced.size)
    if (BEST_LAYOUT_FIRST.compare(after, before) < 0) {
      layout = Layout(same.associate { (b, s) -> b to s } + new.cuts, unplaced + new.unplaced)
    }
  }

  private fun improvePairs(steps: Steps, each: Int) {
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
  private fun improve(some: List<Board>, steps: Steps): Boolean {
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
