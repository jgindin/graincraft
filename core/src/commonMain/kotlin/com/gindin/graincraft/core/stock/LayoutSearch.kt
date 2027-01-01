package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length

/** A piece that strips of its wood may be cut from, as large as it is [measured]. */
internal class Board(val piece: StockPiece, profile: ShopProfile) {
  val size = piece.size.measured()
  val usable = size.usable(profile)
}

/** The sections cut from each board that gives any, and the strips placed nowhere. */
internal class Layout(val cuts: Map<Board, List<PlanSection>>, val unplaced: List<StripNeed>)

/** How many steps pass between two looks at whether the plan is still wanted. */
private const val CHECK_EVERY = 1_000

/**
 * Who follows a plan while it is made.
 *
 * @property trying told of each piece when the search gets to it, and again when it comes back.
 * @property checkStopped called all along, and throws if the plan isn't wanted any more.
 */
internal class PlanWatch(val trying: (StockPiece) -> Unit, val checkStopped: () -> Unit)

/**
 * How much searching may still be done, in steps rather than time, so that results repeat. What is
 * searched meanwhile is told to [watch].
 */
internal class Steps(private var left: Int, private val watch: PlanWatch) {
  val gone: Boolean
    get() = left <= 0

  fun take(steps: Int) {
    val before = left
    left -= steps
    if (before / CHECK_EVERY != left / CHECK_EVERY) watch.checkStopped()
  }

  fun trying(board: Board) = watch.trying(board.piece)

  /** Lets [work] take its share of these steps, when there are [n] to do. */
  fun <T> shareAmong(n: Int, work: (Steps) -> T): T = share(left / n, work)

  /** Lets [work] take at most about [most] of these steps. */
  fun <T> share(most: Int, work: (Steps) -> T): T {
    val share = Steps(minOf(most, left), watch)
    val before = share.left
    return work(share).also { left -= before - share.left }
  }
}

/**
 * The order in which strips are placed: longest first, so that a section is as long as its first
 * strip, then the largest cross-section. Strips of one size come together.
 */
internal val LONGEST_FIRST: Comparator<StripNeed> =
  compareByDescending<StripNeed> { it.length }
    .thenByDescending { it.width.nanometres * it.height.nanometres }
    .thenByDescending { it.width }
    .thenBy { it.orientation }
    .thenBy { it.id }

/**
 * Every strip placed is a few more calls on the stack, which a phone has less of. Searching this
 * many would not get far anyway.
 */
private const val MOST_STRIPS = 400

/**
 * Tries every layout of [strips] on [boards], and keeps the best one that beats [toBeat].
 *
 * It places one strip after another, in each section and on each board it fits, and turns back as
 * soon as what is placed can't become better than the best found ([bestPossible]). Of layouts that
 * differ only in which of two equal strips, sections or boards is which, it tries one.
 *
 * @param strips in [LONGEST_FIRST] order.
 * @param boards in the order they are tried.
 * @param rest the score of the boards this search leaves as they are. [toBeat] has it in it.
 */
internal class LayoutSearch(
  private val strips: List<StripNeed>,
  boards: List<Board>,
  private val kerf: Length,
  private val rules: LeftoverRules,
  private val rest: LayoutScore,
  toBeat: LayoutScore,
) {
  /** Null while nothing beats what there was. */
  var best: Layout? = null
    private set

  private var bestScore = toBeat

  /** For each strip, whether it is the first of its size. */
  private val isNew =
    strips.indices.map { i -> i == 0 || sizeOf(strips[i]) != sizeOf(strips[i - 1]) }

  /** The narrowest rip first, as it uses up the least wood. */
  private val ways = strips.map { strip -> strip.ways().distinct().sortedBy { it.rip } }
  private val stock: List<StockBoard> = stockOf(boards)
  private val leastWood: List<Volume> = leastWoodFrom()
  private val soFar = PartialLayout(kerf, rules)

  /**
   * Whether every layout was tried, or passed over as no better. It is false when [steps] ran out,
   * and for more strips than [MOST_STRIPS], which aren't tried at all.
   */
  fun run(steps: Steps): Boolean {
    if (strips.size > MOST_STRIPS) return false
    place(0, null, steps)
    return !steps.gone
  }

  private fun stockOf(boards: List<Board>): List<StockBoard> {
    val sizes = strips.indices.filter { isNew[it] }
    val lastOfSize = HashMap<PieceSize, StockBoard>()
    val stock = mutableListOf<StockBoard>()
    for (board in boards) {
      val thickest = sizes.flatMap { fitting(it, board) }.maxOfOrNull { it.thickness } ?: continue
      val size = board.size
      val added =
        StockBoard(board, stock.size, lastOfSize[size], thickest, rules.stockThickness(size))
      stock += added
      lastOfSize[size] = added
    }
    return stock
  }

  private fun fitting(i: Int, board: Board): List<Way> =
    if (strips[i].length > board.usable.length) emptyList()
    else ways[i].filter { it.thickness <= board.usable.thickness && it.rip <= board.usable.width }

  /**
   * For each strip, the least wood that it and the ones after it use up: what each takes out of a
   * leftover, had that been worth keeping. The last entry is nothing, for no strips.
   */
  private fun leastWoodFrom(): List<Volume> {
    val each = mutableListOf<Volume>()
    for (i in strips.indices) each += if (isNew[i]) leastWood(i) else each.last()
    return each.asReversed().runningFold(Volume.ZERO, Volume::plus).asReversed()
  }

  private fun leastWood(i: Int): Volume =
    stock
      .flatMap { on ->
        fitting(i, on.board).map { Volume.of(on.thickest, it.rip, strips[i].length) }
      }
      .minOrNull() ?: Volume.ZERO

  /** Where a strip went. One equal to it goes there or further on, never back. */
  private class Place(val section: Int, val way: Int, val startedOn: StockBoard?)

  private fun place(i: Int, before: Place?, steps: Steps) {
    if (i == strips.size) return keepIfBetter()
    val last = before?.takeIf { !isNew[i] }
    if (last !== NOWHERE) {
      joinSection(i, last, steps)
      startSection(i, last, steps)
    }
    soFar.unplaced += strips[i]
    goOn(i, NOWHERE, steps)
    soFar.unplaced.removeLast()
  }

  private fun goOn(i: Int, place: Place, steps: Steps) {
    // Adding up the boards is most of a step's work.
    steps.take(1 + soFar.cut.size)
    if (!steps.gone && BEST_LAYOUT_FIRST.compare(bestPossible(i + 1), bestScore) < 0) {
      place(i + 1, place, steps)
    }
  }

  private fun joinSection(i: Int, last: Place?, steps: Steps) {
    val from = last?.section ?: 0
    // The latest sections are the closest in length.
    for (s in soFar.sections.lastIndex downTo from) {
      val section = soFar.sections[s]
      val again = s == last?.section
      if (!again && soFar.hasTwin(s, if (last == null) 0 else from + 1)) continue
      for (w in (if (again) last.way else 0)..ways[i].lastIndex) {
        if (section.holds(ways[i][w])) {
          soFar.with(s, section.with(strips[i].id, ways[i][w], kerf)) {
            goOn(i, Place(s, w, null), steps)
          }
        }
      }
    }
  }

  private fun startSection(i: Int, last: Place?, steps: Steps) {
    val s = soFar.sections.size
    // Equal strips start sections in the order of the boards, so each set of boards is tried once.
    val from = last?.startedOn?.index ?: 0
    val open = stock.drop(from).filter { !it.hasTwin(from) && it.hasRoomFor(strips[i].length) }
    for (on in open) {
      steps.trying(on.board)
      val section = OpenSection(on, strips[i].length)
      for ((w, way) in ways[i].withIndex()) {
        if (section.holds(way)) {
          soFar.with(s, section.with(strips[i].id, way, kerf)) { goOn(i, Place(s, w, on), steps) }
        }
      }
    }
  }

  /**
   * A score no worse than that of any layout that goes on from here, with the strips from [next]
   * on. More strips only add to most of its parts. For the wood it takes the larger of two: what is
   * used up already, though the strips to come were all cut from waste; and what all the strips use
   * up, though every leftover were worth keeping.
   *
   * The largest leftover may be one of a piece not cut yet, which isn't counted. It needn't be:
   * that piece makes the layout worse by a rule that comes before it.
   */
  private fun bestPossible(next: Int): LayoutScore {
    var used = rest.woodUsed
    var needed = rest.woodUsed + leastWood[next]
    var score = rest + LayoutScore.uncut(soFar.unplaced.size)
    for (on in soFar.cut) {
      val estimate = checkNotNull(on.estimate)
      used += estimate.score.woodUsed
      needed += estimate.woodNeeded
      score += estimate.score
    }
    return score.copy(woodUsed = maxOf(used, needed))
  }

  private fun keepIfBetter() {
    val cuts = soFar.cuts()
    val score =
      cuts.entries.fold(rest + LayoutScore.uncut(soFar.unplaced.size)) { sum, (board, sections) ->
        sum + rules.score(board.size, sections)
      }
    if (BEST_LAYOUT_FIRST.compare(score, bestScore) < 0) {
      bestScore = score
      best = Layout(cuts, soFar.unplaced.toList())
    }
  }

  private companion object {
    val NOWHERE = Place(0, 0, null)
  }
}
