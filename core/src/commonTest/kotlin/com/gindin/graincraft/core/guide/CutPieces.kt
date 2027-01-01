package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.walnutOf
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.wood.Woods

/** Pieces to cut, and the plans that cut them, for the tests of their steps and drawings. */
internal abstract class CutPieces {
  protected val profile = ShopProfile()
  protected val fmt = Examples.fmt
  protected val woods = Woods(emptyList())

  protected fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  protected fun plan(strips: List<StripNeed>, vararg pieces: StockPiece): LumberPlan =
    planLumber(strips, pieces.toList(), profile)

  protected fun LumberPlan.of(piece: StockPiece): PlannedPiece = pieces.single { it.piece == piece }

  /** An edge-grain maple strip: [thickness] from the piece's thickness, [rip] from its width. */
  protected fun strip(id: Int, thickness: Length, rip: Length, length: Length) =
    StripNeed(id, "hard-maple", thickness, rip, length, PartOrientation.EDGE_ON, listOf("1"))

  protected fun maple(thickness: Length, width: Length, length: Length) =
    PlanExamples.piece(
      "map",
      PieceLabel("MAP", listOf(1)),
      "hard-maple",
      PlanExamples.surfaced(thickness, width, length),
    )

  protected val v = plan(walnutOf(Examples.a), PlanExamples.wal14)
  protected val w = plan(walnutOf(Examples.a), PlanExamples.wal14, PlanExamples.wal9)

  protected fun LumberPlan.only(): StockPiece = pieces.single().piece
}
