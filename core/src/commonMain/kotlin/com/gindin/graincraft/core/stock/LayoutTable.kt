package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.units.Length

/**
 * The best layout of [strips] on [boards], if it beats [toBeat], without going through the layouts
 * one by one. Which of several equal strips goes where makes no difference, so all that counts is
 * how many of each size a board gives. A board's strips come from only some of these amounts: it is
 * worked out once what is the best way to cut each amount from each board, and then, a board at a
 * time, what is the best way to cut each amount from the boards so far.
 *
 * That is every layout there is, as long as adding the same to two scores never changes which is
 * better. The number of amounts multiplies with every size of strip, so this is for the few sizes
 * that most designs have of a wood.
 *
 * @param strips in [LONGEST_FIRST] order.
 * @param boards in the order they are used when it makes no difference.
 */
internal class LayoutTable(
  strips: List<StripNeed>,
  private val boards: List<Board>,
  private val kerf: Length,
  private val rules: LeftoverRules,
  toBeat: LayoutScore,
) {
  /** Null while nothing beats what there was. */
  var best: Layout? = null
    private set

  private var bestScore = toBeat
  private val amounts = Amounts(strips)

  /** For each amount, no more wood than it takes. */
  private var leastWood = amounts.total { kind ->
    boards.filter { kind.strip.fits(it.usable) }.minOfOrNull { leastWood(kind, it) } ?: Volume.ZERO
  }

  /** The best of the boards so far to cut each amount from. */
  private val soFar = arrayOfNulls<Boards>(amounts.size)
  private var found: Boards? = null

  /** Whether every layout was considered. When [steps] run out, [best] is the best until then. */
  fun run(steps: Steps): Boolean {
    val choices = SectionChoices(amounts, boards, kerf, steps)
    val cutter = BoardCutter(amounts, choices, kerf, rules, steps, ::canBeBest)
    // Boards of one size are cut alike.
    val cuts =
      boards
        .distinctBy { it.size }
        .associate { board ->
          steps.trying(board)
          board.size to cutter.cutsOf(board)
        }
    raiseLeastWood(cuts.values.flatten())
    // The last one only has to complete a layout, so that had better be the one with the most cuts.
    val inTurn = boards.sortedBy { cuts.getValue(it.size).size }
    for (board in inTurn) {
      steps.trying(board)
      val worthIt = cuts.getValue(board.size).filter { canBeBest(it.score, it.amount) }
      add(board, worthIt, last = board === inTurn.last(), steps)
    }
    best = found?.let(::layout)
    return !steps.gone
  }

  /** Sees what gets better with [board], cut in one of these ways. */
  private fun add(board: Board, cuts: List<BoardCuts>, last: Boolean, steps: Steps) {
    // From the most down, so that what is read was there before this board.
    for (all in amounts.size - 1 downTo 1) {
      if (steps.gone) return
      if (last && amounts.strips - amounts.count(all) > bestScore.unplaced) continue
      steps.take(1 + cuts.size / CUTS_PER_STEP)
      for (cut in cuts) {
        if (amounts.has(all, cut.amount)) {
          val others = all - cut.amount
          val before = soFar[others]
          if (before != null || others == 0) {
            keepIfBetter(all, Boards(before.plus(cut.score), board, cut, before))
          }
        }
      }
    }
  }

  private fun Boards?.plus(score: LayoutScore) = if (this == null) score else this.score + score

  private fun keepIfBetter(amount: Int, boards: Boards) {
    val old = soFar[amount]
    if (old != null && BEST_LAYOUT_FIRST.compare(boards.score, old.score) >= 0) return
    if (!canBeBest(boards.score, amount)) return
    soFar[amount] = boards
    val done = boards.score + LayoutScore.uncut(amounts.strips - amounts.count(amount))
    if (BEST_LAYOUT_FIRST.compare(done, bestScore) < 0) {
      bestScore = done
      found = boards
    }
  }

  /**
   * Whether boards that give [amount] with this [score] can be part of something better than the
   * best so far, if every other strip is placed and takes the least wood it can. Another board also
   * makes the layout worse by rule 3, so a larger leftover of it needn't be counted.
   */
  private fun canBeBest(score: LayoutScore, amount: Int): Boolean {
    val woodUsed = score.woodUsed + leastWood[amounts.size - 1 - amount]
    return BEST_LAYOUT_FIRST.compare(score.copy(woodUsed = woodUsed), bestScore) < 0
  }

  /** What a strip takes from the rack: its rip and length through the whole board. */
  private fun leastWood(kind: Kind, board: Board): Volume {
    val rip = kind.ways.filter { it.fits(board.usable) }.minOf { it.rip }
    return Volume.of(rules.stockThickness(board.size), rip, kind.strip.length)
  }

  /**
   * Looks at what the boards really use up: for the strips that a board gives, their own wood and
   * its share of the kerfs and the waste. The cut that does best in that says what any strips take
   * at the least, as if they were cut out of a thicker board without waste. The thickness is found
   * by halving, to keep to whole numbers.
   */
  private fun raiseLeastWood(cuts: List<BoardCuts>) {
    var thickness: Length? = null
    for (cut in cuts) {
      fun allows(t: Length) = ownWood(cut.amount, t) <= cut.score.woodUsed
      if (thickness != null && allows(thickness)) continue
      var low = Length.ZERO
      var high = thickness ?: THICKEST_WORTH
      while (high - low > Length(1)) {
        val middle = Length((low.nanometres + high.nanometres) / 2)
        if (allows(middle)) low = middle else high = middle
      }
      thickness = low
    }
    val t = thickness ?: return
    leastWood = leastWood.mapIndexed { amount, least -> maxOf(least, ownWood(amount, t)) }
  }

  /** The wood in this amount of strips if they were [thickness] thick. */
  private fun ownWood(amount: Int, thickness: Length): Volume =
    amounts.kinds.foldIndexed(Volume.ZERO) { k, sum, kind ->
      sum + Volume.of(thickness, kind.ways.first().rip, kind.strip.length * amounts.of(amount, k))
    }

  /** Gives each board its strips, those with the lowest numbers first. */
  private fun layout(last: Boards): Layout {
    val left = amounts.kinds.map { it.strips.toMutableList() }
    val used = generateSequence(last) { it.before }.toList().asReversed()
    return Layout(used.associate { it.board to it.cuts.sections.take(left) }, left.flatten())
  }
}

/** The boards used so far: the [last] one, and those [before] it. */
private class Boards(
  val score: LayoutScore,
  val board: Board,
  val cuts: BoardCuts,
  val before: Boards?,
)

/** How many cuts of a board are tried with an amount in about the time of a step. */
private const val CUTS_PER_STEP = 16

/** Thicker than a board would have to be for its strips to take so much wood without waste. */
private val THICKEST_WORTH = Length.inches(80)

internal fun Way.fits(usable: UsableSize) = thickness <= usable.thickness && rip <= usable.width
