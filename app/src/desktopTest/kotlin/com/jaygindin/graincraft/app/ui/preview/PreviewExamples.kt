package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.jaygindin.graincraft.app.platform.SkiaArgbImageFactory
import com.jaygindin.graincraft.app.ui.diagram.LocalDiagramDispatcher
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.CompiledDesign
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.EdgeTreatments
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import kotlinx.coroutines.Dispatchers

/**
 * The worked examples A, B, C, D, E, E2, F, G and H, and the face-grain [faceG] and [faceH],
 * compiled with the default shop profile.
 */
object PreviewExamples {
  val woods = Woods(emptyList())
  private val fmt = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)

  fun inch(w: Int, n: Int = 0, d: Int = 1): Length = Length.inches(w, n, d)

  private fun design(mode: GrainMode, finished: Dimensions, pattern: PatternSpec) =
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
  val a =
    design(
      GrainMode.END_GRAIN,
      Dimensions(inch(18), inch(12), inch(1, 1, 2)),
      PatternSpec.Checkerboard("black-walnut", "hard-maple", inch(1, 1, 2)),
    )

  /** Edge-grain stripes, walnut, maple and cherry, 16 × 8-1/4 × 1-1/4. */
  val b =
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
  val c =
    design(
      GrainMode.END_GRAIN,
      Dimensions(inch(17, 1, 4), inch(12), inch(1, 1, 2)),
      PatternSpec.Brick("american-cherry", "hard-maple", inch(3), inch(1, 1, 2), inch(0, 1, 4)),
    )

  /**
   * End-grain tumbling cubes, 15 × 12 × 1-1/2 with a 1" target edge: maple tops, walnut left faces
   * and cherry right faces (the core's example D).
   */
  val d =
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

  /** End-grain chevron at 45°, 16 × 12 × 1-1/2: walnut and maple 1/2" stripes in 1-1/2" columns. */
  val e =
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
  val e2 = e.copy(pattern = (e.pattern as PatternSpec.Chevron).copy(angleDegrees = 30))

  /**
   * End-grain basketweave, cells of walnut, maple and walnut, 15 × 12 × 1-1/2 with 1-1/2" cells:
   * the core's example F.
   */
  val f =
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

  /** Example G: a pixel grid of 8 × 10 cells of 1-1/2" on a 15 × 12 × 1-1/2 board. */
  val g =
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
   * Example H: end-grain chaotic in walnut, maple and cherry, 12 × 12 × 1-1/2, strips 1/2" to
   * 1-1/2", rows shifted up to 1", 1-1/2" rows, seed 42 (the core's example H).
   */
  val h =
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
   * Face-grain stripes, walnut 3", maple 5", walnut 3", 16 × 11 × 3/4: the face-grain design's
   * example G (the core's `exampleG`).
   */
  val faceG =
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

  /**
   * Bookmatched walnut with a 1/4" maple seam, 16 × 11 × 3/4: the face-grain design's example H
   * (the core's `exampleH`).
   */
  val faceH =
    design(
      GrainMode.FACE_GRAIN,
      Dimensions(inch(16), inch(11), inch(0, 3, 4)),
      PatternSpec.Bookmatch("black-walnut", Strip("hard-maple", inch(0, 1, 4))),
    )

  fun compile(design: BoardDesign): CompiledDesign {
    val result = DesignCompiler.compile(design, woods, ShopProfile(), fmt)
    return (result as? CompileResult.Ok)?.compiled ?: error("Example does not compile: $result")
  }
}

/**
 * [content] in the light theme with the desktop bitmap factory, as the app provides them, with
 * diagrams placed at once so they are drawn when the UI is idle.
 */
@Composable
fun PreviewHost(content: @Composable () -> Unit) {
  GrainCraftTheme(dark = false) {
    CompositionLocalProvider(
      LocalArgbImageFactory provides SkiaArgbImageFactory,
      LocalDiagramDispatcher provides Dispatchers.Unconfined,
    ) {
      Surface { content() }
    }
  }
}
