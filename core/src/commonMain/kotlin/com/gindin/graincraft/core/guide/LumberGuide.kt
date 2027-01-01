package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.stripIdsOf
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

/** [count] copies of [part] to mill: [from] a piece, or from lumber to buy when it is null. */
internal class MillRow(val part: CutPart, val count: Int, val from: PieceStrips?)

/** The strips that [piece] gives of a part, by their ids. */
internal class PieceStrips(val piece: StockPiece, val stripIds: List<Int>)

/** The parts in their order, each split by where its copies come from, the owner's pieces first. */
private fun millRows(parts: List<CutPart>, plan: LumberPlan): List<MillRow> {
  val pieceOf =
    plan.pieces
      .flatMap { planned ->
        planned.sections.flatMap { it.strips }.map { it.stripId to planned.piece }
      }
      .toMap()
  return parts.zip(stripIdsOf(parts)).flatMap { (part, ids) ->
    ids
      .groupBy { pieceOf[it] }
      .map { (piece, alike) ->
        MillRow(part, alike.size, piece?.let { PieceStrips(it, alike) })
      }
      .sortedBy { it.from == null }
  }
}
