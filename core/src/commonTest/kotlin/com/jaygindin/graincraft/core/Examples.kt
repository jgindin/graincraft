package com.jaygindin.graincraft.core

import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.EdgeTreatments
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.UnitFormatter

/** The worked examples A, B, C, F and G as whole designs, with catalog species ids. */
object Examples {
  val fmt = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)

  fun inch(w: Int, n: Int = 0, d: Int = 1): Length = Length.inches(w, n, d)

  fun design(mode: GrainMode, finished: Dimensions, pattern: PatternSpec): BoardDesign =
    BoardDesign(
      id = "example",
      name = "Example",
      revision = 1,
      updatedAtMillis = 0,
      grainMode = mode,
      finished = finished,
      pattern = pattern,
      edges = EdgeTreatments(),
    )

  /** End-grain checkerboard, walnut and maple, 18 × 12 × 1-1/2 with 1-1/2" cells. */
  val a: BoardDesign =
    design(
      GrainMode.END_GRAIN,
      Dimensions(inch(18), inch(12), inch(1, 1, 2)),
      PatternSpec.Checkerboard("black-walnut", "hard-maple", inch(1, 1, 2)),
    )

  /** Edge-grain stripes, walnut, maple and cherry, 16 × 8-1/4 × 1-1/4. */
  val b: BoardDesign =
    design(
      GrainMode.EDGE_GRAIN,
      Dimensions(inch(16), inch(8, 1, 4), inch(1, 1, 4)),
      PatternSpec.Stripes(
        listOf(
          Strip("black-walnut", inch(1, 1, 2)),
          Strip("hard-maple", inch(0, 3, 4)),
          Strip("american-cherry", inch(1, 1, 2)),
          Strip("hard-maple", inch(0, 3, 4)),
          Strip("american-cherry", inch(1, 1, 2)),
          Strip("hard-maple", inch(0, 3, 4)),
          Strip("black-walnut", inch(1, 1, 2)),
        ),
      ),
    )

  /** End-grain brick, cherry bricks and maple mortar, 17-1/4 × 12 × 1-1/2. */
  val c: BoardDesign =
    design(
      GrainMode.END_GRAIN,
      Dimensions(inch(17, 1, 4), inch(12), inch(1, 1, 2)),
      PatternSpec.Brick("american-cherry", "hard-maple", inch(3), inch(1, 1, 2), inch(0, 1, 4)),
    )

  /**
   * End-grain basketweave, cells of walnut, maple and walnut, 15 × 12 × 1-1/2 with 1-1/2" cells.
   */
  val f: BoardDesign =
    design(
      GrainMode.END_GRAIN,
      Dimensions(inch(15), inch(12), inch(1, 1, 2)),
      PatternSpec.Basketweave(listOf("black-walnut", "hard-maple", "black-walnut"), inch(1, 1, 2)),
    )

  /** Example G's five painted rows: maple, walnut and cherry, rows 3 and 5 like rows 2 and 1. */
  private val gRows =
    listOf(
      listOf(0, 0, 0, 0, 0, 0, 0, 0),
      listOf(0, 1, 1, 0, 0, 2, 2, 0),
      listOf(0, 2, 2, 0, 0, 1, 1, 0),
      listOf(1, 1, 1, 1, 1, 1, 1, 1),
      listOf(0, 0, 0, 0, 0, 0, 0, 0),
    )

  /**
   * End-grain pixel grid, 8 × 10 cells of 1-1/2" on a 15 × 12 × 1-1/2 board: five painted rows,
   * repeated.
   */
  val g: BoardDesign =
    design(
      GrainMode.END_GRAIN,
      Dimensions(inch(15), inch(12), inch(1, 1, 2)),
      PatternSpec.PixelGrid(
        columns = 8,
        rows = 10,
        palette = listOf("hard-maple", "black-walnut", "american-cherry"),
        cells = (gRows + gRows).flatten(),
      ),
    )
}
