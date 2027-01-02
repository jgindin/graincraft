package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.sum

/** [edges] has one entry per section; null where nothing usable is left. */
data class Leftovers(val end: PieceSize?, val edges: List<PieceSize?>)

/**
 * What a piece of [size] leaves once [sections] are crosscut from it and ripped, a kerf lost to
 * each cut. The end is uncut on its faces and edges, so it stays as the piece was entered. An edge
 * offcut has been planed with its section, and lies beyond the usable width's last rip.
 */
fun leftovers(size: PieceSize, sections: List<PlanSection>, profile: ShopProfile): Leftovers {
  val usable = size.usable(profile)
  val kerf = profile.kerf
  val along = sections.map { it.length }.sum() + kerf * sections.size
  val edges = sections.map { section ->
    val across = section.strips.map { it.rip }.sum() + kerf * section.strips.size
    edgeLeft(section.planedTo, usable.width - across, section.length)
  }
  return Leftovers(endLeft(size, along), edges)
}

/** What is left of a piece after its sections, which take [along] with a kerf after each. */
internal fun endLeft(size: PieceSize, along: Length): PieceSize? =
  size.copy(length = size.length - along).ifLargeEnough()

/** What is left beside a section's strips, [width] wide. */
internal fun edgeLeft(planedTo: Length, width: Length, length: Length): PieceSize? =
  PieceSize(PieceThickness.Surfaced(planedTo), width, length).ifLargeEnough()

/** Null when a dimension is used up, or smaller than any piece may be. */
private fun PieceSize.ifLargeEnough(): PieceSize? = takeUnless { it.isTooSmall() }

/** An end shorter than this has no room to pencil a label on, and is scrap. */
private val SHORTEST_LABELLED = Length.inches(1)

/** Whether the end left over is long enough to keep the piece's label. */
internal val Leftovers.endKeepsLabel: Boolean
  get() = end != null && end.length >= SHORTEST_LABELLED

/**
 * What a piece leaves, with the label that each part of it is to carry. The labels of the edge
 * offcuts are in the order of [Leftovers.edges]; null where there is no offcut, or one not worth
 * keeping.
 */
data class LabelledLeftovers(
  val sizes: Leftovers,
  val end: PieceLabel?,
  val edges: List<PieceLabel?>,
)

/**
 * What each piece of [plan] leaves. It is not by the piece's id, as a board in progress can have a
 * piece more than once.
 */
fun Rack.leftoversOf(
  plan: LumberPlan,
  profile: ShopProfile,
): Map<PlannedPiece, LabelledLeftovers> = plan.pieces.associateWith { leftoversOf(it, profile) }

/**
 * What a planned piece leaves. The edge offcuts worth keeping have the labels this rack gives when
 * they are recorded in their order as cut from the piece. Nothing is handed out here, so another
 * cut recorded first changes them. The offcuts of a cut that is done have none here: they are in
 * the rack by now, as large as they turned out.
 *
 * Two pieces with one label, as a hand edit could leave, are both given the same labels here. Once
 * one of them is recorded the other's move on, so no two offcuts share one.
 */
fun Rack.leftoversOf(planned: PlannedPiece, profile: ShopProfile): LabelledLeftovers {
  val (piece, sections) = planned
  val rules = LeftoverRules(profile)
  val sizes = leftovers(piece.size, sections, profile)
  val kept = sizes.edges.map { !planned.cut && it != null && rules.keeps(it) }
  val labels = nextChildren(piece.label, kept.count { it }).iterator()
  val end = piece.label.takeIf { sizes.endKeepsLabel }
  return LabelledLeftovers(sizes, end, kept.map { if (it) labels.next() else null })
}
