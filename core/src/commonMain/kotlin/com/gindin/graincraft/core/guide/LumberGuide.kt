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

/** The strips that [piece] gives of a part, by their ids, and whether they are [cut] already. */
internal class PieceStrips(val piece: StockPiece, val stripIds: List<Int>, val cut: Boolean)

/** The parts in their order, each split by where its copies come from, the owner's pieces first. */
private fun millRows(parts: List<CutPart>, plan: LumberPlan): List<MillRow> {
  val pieces = plan.pieces.map { it.piece }.associateBy { it.id }
  // By id, as a piece cut more than once has another size each time, and apart from a cut that is
  // still to make in the same piece.
  val sourceOf =
    plan.pieces
      .flatMap { planned ->
        planned.gives.map { it.stripId to (planned.piece.id to planned.cut) }
      }
      .toMap()
  return parts.zip(stripIdsOf(parts, plan.strips)).flatMap { (part, ids) ->
    ids
      .groupBy { sourceOf[it] }
      .map { (source, alike) ->
        val from = source?.let { (pieceId, cut) ->
          PieceStrips(pieces.getValue(pieceId), alike.filterNotNull().sorted(), cut)
        }
        MillRow(part, alike.size, from)
      }
      .sortedBy { it.from == null }
  }
}
