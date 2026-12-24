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

/**
 * The worked examples A to H, with E2, as whole designs, with catalog species ids. The face-grain
 * design names its own examples G to J, which are [exampleG] to [exampleJ] here, since `g` and `h`
 * are the phase 2a examples.
 */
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
   * End-grain tumbling cubes, 15 × 12 × 1-1/2 with a 1" target edge: hard maple tops, black walnut
   * left faces and american cherry right faces.
   */
  val d: BoardDesign =
    design(
      GrainMode.END_GRAIN,
      Dimensions(inch(15), inch(12), inch(1, 1, 2)),
      PatternSpec.TumblingCubes(
        top = "hard-maple",
        left = "black-walnut",
        right = "american-cherry",
        targetEdge = inch(1),
      ),
    )

  /**
   * End-grain chevron at 45°, 16 × 12 × 1-1/2: stripes of walnut and maple 1/2" each, in columns of
   * 1-1/2".
   */
  val e: BoardDesign =
    design(
      GrainMode.END_GRAIN,
      Dimensions(inch(16), inch(12), inch(1, 1, 2)),
      PatternSpec.Chevron(
        listOf(Strip("black-walnut", inch(0, 1, 2)), Strip("hard-maple", inch(0, 1, 2))),
        targetColumn = inch(1, 1, 2),
        angleDegrees = 45,
      ),
    )

  /** Example E at 30°. */
  val e2: BoardDesign = e.copy(pattern = (e.pattern as PatternSpec.Chevron).copy(angleDegrees = 30))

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

  /**
   * End-grain chaotic, walnut, maple and cherry, 12 × 12 × 1-1/2: strips 1/2" to 1-1/2", rows
   * shifted up to 1", 1-1/2" rows, seed 42.
   */
  val h: BoardDesign =
    design(
      GrainMode.END_GRAIN,
      Dimensions(inch(12), inch(12), inch(1, 1, 2)),
      PatternSpec.Chaotic(
        species = listOf("black-walnut", "hard-maple", "american-cherry"),
        minWidth = inch(0, 1, 2),
        maxWidth = inch(1, 1, 2),
        maxShift = inch(1),
        rowHeight = inch(1, 1, 2),
        seed = 42,
      ),
    )

  /**
   * Example H's strips left to right across W1 = 14-1/4, as (species index, width in sixteenths),
   * recorded from the pinned generator. The last is the thirteenth strip, drawn 9/16, with the 3/16
   * left for a fourteenth merged into it.
   */
  val hStrips: List<Pair<Int, Long>> =
    listOf(
      1 to 21L,
      0 to 16L,
      2 to 20L,
      1 to 22L,
      2 to 10L,
      0 to 14L,
      2 to 11L,
      0 to 18L,
      2 to 22L,
      1 to 14L,
      2 to 24L,
      0 to 24L,
      1 to 12L,
    )

  /** Example H's eight rows as (turned 180°, shift in sixteenths), from the pinned generator. */
  val hRows: List<Pair<Boolean, Long>> =
    listOf(
      false to 8L,
      true to -15L,
      true to 10L,
      true to -14L,
      true to 16L,
      false to 16L,
      false to -8L,
      true to -5L,
    )

  /** Face-grain stripes, walnut 3", maple 5", walnut 3", 16 × 11 × 3/4. */
  val exampleG: BoardDesign =
    design(
      GrainMode.FACE_GRAIN,
      Dimensions(inch(16), inch(11), inch(0, 3, 4)),
      PatternSpec.Stripes(
        listOf(
          Strip("black-walnut", inch(3)),
          Strip("hard-maple", inch(5)),
          Strip("black-walnut", inch(3)),
        ),
      ),
    )

  /** Example G 1-3/4" thick: `T + a` is 1-13/16", thicker than the thickest stock. */
  val exampleI: BoardDesign =
    exampleG.copy(finished = exampleG.finished.copy(thickness = inch(1, 3, 4)))

  /** Bookmatched walnut with a 1/4" maple seam, 16 × 11 × 3/4. */
  val exampleH: BoardDesign =
    design(
      GrainMode.FACE_GRAIN,
      Dimensions(inch(16), inch(11), inch(0, 3, 4)),
      PatternSpec.Bookmatch("black-walnut", Strip("hard-maple", inch(0, 1, 4))),
    )

  /** Bookmatched cherry with no seam, 16 × 10 × 1/2. */
  val exampleJ: BoardDesign =
    design(
      GrainMode.FACE_GRAIN,
      Dimensions(inch(16), inch(10), inch(0, 1, 2)),
      PatternSpec.Bookmatch("american-cherry"),
    )
}
