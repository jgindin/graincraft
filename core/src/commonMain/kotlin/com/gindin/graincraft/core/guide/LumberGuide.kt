package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.StockPiece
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
  val steps = millSteps(g, millRows(cutList, plan))
  return copy(
    stages = stages.map { if (it.kind == StageKind.MILL) it.copy(steps = steps) else it },
  )
}

/** [count] copies of [part] milled alike: [from] a piece, or from lumber to buy when it is null. */
internal class MillRow(val part: CutPart, val count: Int, val from: PieceCut?)

/**
 * How [piece] gives a strip: planed to [planedTo] unless it is that thick already, ripped to [rip],
 * then planed to [planedAgainTo] when its section holds a thicker strip.
 */
internal data class PieceCut(
  val piece: StockPiece,
  val planedTo: Length?,
  val rip: Length,
  val planedAgainTo: Length?,
)

/** The parts in their order, each split by where its copies come from, the owner's pieces first. */
private fun millRows(parts: List<CutPart>, plan: LumberPlan): List<MillRow> {
  val cuts = HashMap<Int, PieceCut>()
  for (planned in plan.pieces) {
    for (section in planned.sections) {
      val planedTo = section.planedBeforeRipping(planned.piece.size.thickness)
      for (strip in section.strips) {
        cuts[strip.stripId] =
          PieceCut(planned.piece, planedTo, strip.rip, section.planedAfterRipping(strip))
      }
    }
  }
  // Strips are numbered from 0 through the parts.
  var id = 0
  return parts.flatMap { part ->
    List(part.count) { cuts[id++] }
      .groupingBy { it }
      .eachCount()
      .map { (from, count) -> MillRow(part, count, from) }
      .sortedBy { it.from == null }
  }
}
