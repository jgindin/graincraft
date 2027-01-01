package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.stripIdsOf
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods

/**
 * The same design with its milling stage telling which piece each strip comes from. [plan] is for
 * the strips of this design's own cut list. With no piece planned it is this very design.
 */
fun CompiledDesign.withLumber(
  plan: LumberPlan,
  woods: Woods,
  profile: ShopProfile,
  f: UnitFormatter,
): CompiledDesign {
  if (plan.pieces.isEmpty()) return this
  val known = woods.withExtra(design.embeddedCustomWoods)
  val g = guideContext(design, run, RecipeStages(run).species, known, profile, f)
  val steps = millSteps(g, millRows(cutList, plan, profile.kerf))
  return copy(
    stages = stages.map { if (it.kind == StageKind.MILL) it.copy(steps = steps) else it },
  )
}

/**
 * [count] copies of [part] milled alike: [from] a piece, in [sections] of its sections, or from
 * lumber to buy when it is null.
 */
internal class MillRow(
  val part: CutPart,
  val count: Int,
  val from: PieceCut?,
  val sections: Int = 0,
)

/**
 * How [piece] gives a strip: crosscut to [crosscutTo] unless its section takes all that is left of
 * the piece, planed to [planedTo] unless it is that thick already, ripped to [rip], then planed to
 * [planedAgainTo] when its section holds a thicker strip.
 */
internal data class PieceCut(
  val piece: StockPiece,
  val crosscutTo: Length?,
  val planedTo: Length?,
  val rip: Length,
  val planedAgainTo: Length?,
)

/** A strip's [cut], and which [section] of its piece it is in. */
private class StripCut(val cut: PieceCut, val section: Int)

/** The cut of each planned strip, by its id. */
private fun stripCuts(plan: LumberPlan, kerf: Length): Map<Int, StripCut> = buildMap {
  for (planned in plan.pieces) {
    val crosscuts = planned.crosscuts(kerf)
    planned.sections.forEachIndexed { i, section ->
      val crosscutTo = section.length.takeIf { crosscuts[i] }
      val planedTo = section.planedBeforeRipping(planned.piece.size.thickness)
      for (strip in section.strips) {
        val again = section.planedAfterRipping(strip)
        val cut = PieceCut(planned.piece, crosscutTo, planedTo, strip.rip, again)
        put(strip.stripId, StripCut(cut, i))
      }
    }
  }
}

/** The parts in their order, each split by where its copies come from, the owner's pieces first. */
private fun millRows(parts: List<CutPart>, plan: LumberPlan, kerf: Length): List<MillRow> {
  val cuts = stripCuts(plan, kerf)
  return parts.zip(stripIdsOf(parts)).flatMap { (part, ids) ->
    ids
      .map { cuts[it] }
      .groupBy { it?.cut }
      .map { (from, alike) ->
        MillRow(part, alike.size, from, alike.mapNotNull { it?.section }.distinct().size)
      }
      .sortedBy { it.from == null }
  }
}
