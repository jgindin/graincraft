package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.guide.joinAnd
import com.gindin.graincraft.core.wood.Woods

// What the Lumber tab and the shop packet both say of a board's lumber.

/** `1 strip`, or `4 Black Walnut strips` of a [wood]. */
fun stripCount(n: Int, wood: String? = null): String =
  listOfNotNull("$n", wood, if (n == 1) "strip" else "strips").joinToString(" ")

/** What a free piece could give a board in progress of the strips it misses. */
fun canGiveText(offered: PlannedPiece): String =
  "${offered.piece.label} can give ${stripCount(offered.gives.size)}."

/**
 * Those of the [unplaced] strips whose wood is [owned], or null when there are none. A cleverer
 * layout might fit them, so it does not say that they can't be cut from it.
 */
fun notPlannedText(unplaced: List<StripNeed>, owned: Set<String>, woods: Woods): String? {
  val byWood =
    unplaced
      .filter { it.woodId in owned }
      .groupBy { it.woodId }
      .map { (id, strips) -> stripCount(strips.size, woods.byId(id)?.name ?: id) }
  return if (byWood.isEmpty()) null else "Not planned from your lumber: ${joinAnd(byWood)}."
}
