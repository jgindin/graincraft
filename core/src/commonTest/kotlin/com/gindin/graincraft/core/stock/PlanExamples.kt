package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.assertIs

/** The lumber of the design's worked examples V to Z, and the designs they plan. */
object PlanExamples {
  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  fun piece(id: String, label: PieceLabel, woodId: String, size: PieceSize): StockPiece =
    StockPiece(id, label, woodId, size, addedAtMillis = 0)

  fun surfaced(t: Length, w: Length, l: Length) = PieceSize(PieceThickness.Surfaced(t), w, l)

  fun rough(n: Nominal, w: Length, l: Length) = PieceSize(PieceThickness.Rough(n), w, l)

  val wal14 =
    piece(
      "wal14",
      PieceLabel("WAL", listOf(14)),
      "black-walnut",
      rough(Nominal.EIGHT_QUARTER, inch(6, 1, 4), inch(50)),
    )
  val wal9 =
    piece(
      "wal9",
      PieceLabel("WAL", listOf(9)),
      "black-walnut",
      surfaced(inch(1, 3, 4), inch(1, 3, 4), inch(24)),
    )
  val wal20 =
    piece(
      "wal20",
      PieceLabel("WAL", listOf(20)),
      "black-walnut",
      surfaced(inch(1, 3, 4), inch(6), inch(22)),
    )
  val map3 =
    piece(
      "map3",
      PieceLabel("MAP", listOf(3)),
      "hard-maple",
      rough(Nominal.EIGHT_QUARTER, inch(4), inch(20)),
    )

  /** Every design in [Examples]. */
  val designs: List<BoardDesign> =
    with(Examples) {
      listOf(a, b, c, d, e, e2, f, g, h, exampleG, exampleI, exampleH, exampleJ)
    }

  /**
   * The designs the default shop can build. `exampleI` is left out because it is meant to fail: its
   * face grain is thicker than the thickest stock.
   */
  val buildable: List<BoardDesign> = designs - Examples.exampleI
}

/** The design compiled with the default shop; fails the test when it can't be built in it. */
fun compiled(design: BoardDesign): CompiledDesign {
  val result = DesignCompiler.compile(design, Woods(emptyList()), ShopProfile(), Examples.fmt)
  return assertIs<CompileResult.Ok>(result, design.pattern.toString()).compiled
}

fun stripsFor(design: BoardDesign): List<StripNeed> = stripsOf(compiled(design).cutList)

fun walnutOf(design: BoardDesign): List<StripNeed> =
  stripsFor(design).filter { it.woodId == "black-walnut" }
