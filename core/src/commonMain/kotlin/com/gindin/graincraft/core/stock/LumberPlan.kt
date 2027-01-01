package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.fabrication.PartFromPieces
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.sum
import kotlinx.serialization.Serializable

/** A strip's place in a section: it is planed to `thickness` and ripped `rip` wide. */
@Serializable data class PlacedStrip(val stripId: Int, val thickness: Length, val rip: Length)

/** A crosscut length of a piece, planed once and then ripped into its strips. */
@Serializable
data class PlanSection(val length: Length, val strips: List<PlacedStrip>) {
  /** The thickest strip: thinner ones are planed again after ripping. */
  val planedTo: Length
    get() = strips.maxOf { it.thickness }
}

/**
 * A piece and the sections to crosscut from it, in order; `cut` once that is done, and then the
 * piece has the size it was cut from. [strips] are then those it was cut for, which may not be the
 * plan's, and [notHeld] those of them that the board doesn't have from it: they were spoiled, or it
 * doesn't want them now.
 */
data class PlannedPiece(
  val piece: StockPiece,
  val sections: List<PlanSection>,
  val cut: Boolean = false,
  val strips: List<StripNeed> = emptyList(),
  val notHeld: Set<Int> = emptySet(),
) {
  /** The strips that come from this piece, without those [notHeld]. */
  val gives: List<PlacedStrip>
    get() = sections.flatMap { it.strips }.filter { it.stripId !in notHeld }
}

/**
 * Which strips come from which pieces. The strips are in cut-list order, whatever their ids, the
 * pieces in label order and the unplaced strips in id order. A board in progress can have a piece
 * more than once: each time it was cut, and what is left of it claimed again.
 */
data class LumberPlan(
  val strips: List<StripNeed>,
  val pieces: List<PlannedPiece>,
  val unplaced: List<StripNeed>,
)

/**
 * Matches strips to the pieces of their wood by the rules of [BEST_LAYOUT_FIRST]. Every piece given
 * is offered, so the caller leaves out removed and claimed ones. A placed strip fits; an unplaced
 * one might still fit with a layout that wasn't tried.
 *
 * A wood of many different strips takes a while from a large rack. So [checkStopped] is called all
 * along, and can throw when nobody waits for the plan any more.
 */
fun planLumber(
  strips: List<StripNeed>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
  checkStopped: () -> Unit = {},
): LumberPlan = searchLumber(strips, pieces, profile, watch = PlanWatch({}, checkStopped)).plan

/** [exhaustive] when every layout was tried, so that none is better. Nothing shown says so. */
internal class LumberSearch(val plan: LumberPlan, val exhaustive: Boolean)

/**
 * [planLumber], searching as far as [budget]. Each wood is a search of its own, except that the
 * table, which takes by far the longest, has one count of steps for them all.
 */
internal fun searchLumber(
  strips: List<StripNeed>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
  budget: SearchBudget = LONG,
  watch: PlanWatch = PlanWatch({}, {}),
): LumberSearch {
  val boards =
    pieces
      .sortedWith(compareBy<StockPiece> { it.label }.thenBy { it.id })
      .map { Board(it, profile) }
      .groupBy { it.piece.woodId }
  val unplaced = mutableListOf<StripNeed>()
  val searches = mutableListOf<WoodSearch>()
  val table = Steps(budget.table, watch)
  for ((wood, needed) in strips.sortedWith(LONGEST_FIRST).groupBy { it.woodId }) {
    watch.checkStopped()
    val sizes = needed.distinctBy { it.copy(id = 0) }
    val ofWood = boards[wood].orEmpty().filter { board -> sizes.any { it.fits(board.usable) } }
    val (possible, tooBig) = needed.partition { strip -> ofWood.any { strip.fits(it.usable) } }
    unplaced += tooBig
    if (possible.isNotEmpty()) {
      searches += WoodSearch(possible, ofWood, profile).also { it.quick(budget, table, watch) }
    }
  }
  val hard = searches.filter { !it.exhaustive }
  val longer = Steps(budget.longer, watch)
  // Each has its share of what is left, so that the first doesn't leave the others without.
  hard.forEachIndexed { i, wood ->
    longer.shareAmong(hard.size - i) { wood.longer(budget, it) }
  }
  val planned = searches.flatMap { search ->
    unplaced += search.layout.unplaced
    search.layout.cuts.map { (board, cuts) -> PlannedPiece(board.piece, inOrder(cuts)) }
  }
  val byLabel = compareBy<PlannedPiece> { it.piece.label }.thenBy { it.piece.id }
  val plan = LumberPlan(strips, planned.sortedWith(byLabel), unplaced.sortedBy { it.id })
  return LumberSearch(plan, searches.all { it.exhaustive })
}

/** Whether these sections, planned for some piece, can be cut from one of this size. */
internal fun UsableSize.holds(sections: List<PlanSection>, kerf: Length): Boolean {
  val along = sections.map { it.length }.sum() + kerf * maxOf(sections.size - 1, 0)
  return along <= length &&
    sections.all { section ->
      val across = section.strips.map { it.rip }.sum() + kerf * (section.strips.size - 1)
      across <= width && section.strips.all { it.thickness <= thickness }
    }
}

/** The longest sections first, so that equal ones share a stop setting, then the thickest. */
private fun inOrder(sections: List<PlanSection>) =
  sections.sortedWith(
    compareByDescending<PlanSection> { it.length }
      .thenByDescending { it.planedTo }
      .thenBy { section -> section.strips.minOf { it.stripId } },
  )

/** What the plan's pieces give of each of [parts], the cut list it was made for. */
fun LumberPlan.fromPieces(parts: List<CutPart>): List<PartFromPieces> =
  stripIdsOf(parts, strips).map { ids ->
    val used = pieces.filter { piece -> piece.gives.any { it.stripId in ids } }
    val labels = used.map { "${it.piece.label}${if (it.cut) " (cut)" else ""}" }.distinct()
    PartFromPieces(labels, null in ids || unplaced.any { it.id in ids })
  }
