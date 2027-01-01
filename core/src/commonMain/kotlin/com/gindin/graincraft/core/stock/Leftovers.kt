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
private fun PieceSize.ifLargeEnough(): PieceSize? = takeIf {
  SizeError.TOO_SMALL !in errors().values
}
