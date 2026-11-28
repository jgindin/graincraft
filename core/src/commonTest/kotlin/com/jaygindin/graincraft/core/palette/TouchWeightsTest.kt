package com.jaygindin.graincraft.core.palette

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.layout.BoardLayout
import com.jaygindin.graincraft.core.layout.Fibre
import com.jaygindin.graincraft.core.layout.Piece
import com.jaygindin.graincraft.core.layout.Point
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TouchWeightsTest {
  private fun layoutOf(design: BoardDesign): BoardLayout {
    val r = DesignCompiler.compile(design, Woods(emptyList()), ShopProfile(), Examples.fmt)
    assertTrue(r is CompileResult.Ok, "expected Ok but was $r")
    return r.compiled.layout
  }

  private fun len(units: Int) = Length(units * UNIT)

  /** A piece covering the grid rectangle `[x0, x1] x [y0, y1]`, in units of one inch-ish. */
  private fun piece(x0: Int, y0: Int, x1: Int, y1: Int, role: Int) =
    Piece(
      polygon =
        listOf(
          Point(len(x0), len(y0)),
          Point(len(x1), len(y0)),
          Point(len(x1), len(y1)),
          Point(len(x0), len(y1)),
        ),
      speciesId = "x",
      fibre = Fibre.Z,
      sourceStrip = 0,
      seedIndex = 0,
      laminationIndex = 0,
      sliceIndex = null,
      role = StripRole.PLAIN,
      woodRole = role,
      transform = Affine2.IDENTITY,
      panelName = "p",
    )

  private fun layout(vararg pieces: Piece) =
    BoardLayout(Dimensions(len(4), len(4), len(1)), pieces.toList())

  @Test
  fun checkerboardHasOnePairOfWeightOne() {
    val w = touchWeights(layoutOf(Examples.a))
    assertEquals(setOf(0 to 1), w.keys)
    assertEquals(1.0, w.getValue(0 to 1), 1e-9)
  }

  @Test
  fun brickHasABrickMortarPair() {
    val w = touchWeights(layoutOf(Examples.c))
    assertEquals(setOf(0 to 1), w.keys)
    assertEquals(1.0, w.getValue(0 to 1), 1e-9)
  }

  @Test
  fun paintedGridCountsOnlyRealAdjacencies() {
    // 0 1
    // 2 0   the two 0s and the 1 and 2 meet only at corners (1 and 2) or edges (0 with each).
    val w =
      touchWeights(
        layout(
          piece(0, 0, 1, 1, 0),
          piece(1, 0, 2, 1, 1),
          piece(0, 1, 1, 2, 2),
          piece(1, 1, 2, 2, 0),
        ),
      )
    assertEquals(setOf(0 to 1, 0 to 2), w.keys)
    assertEquals(0.5, w.getValue(0 to 1), 1e-9)
    assertEquals(0.5, w.getValue(0 to 2), 1e-9)
  }

  @Test
  fun partialOverlapsAreWeightedByLength() {
    // A (role 0) spans x 0..3 on top. Below it: B (role 1) x 0..1 and C (role 2) x 1..3, and B
    // and C meet along a vertical edge of length 1.
    val w = touchWeights(layout(piece(0, 0, 3, 1, 0), piece(0, 1, 1, 2, 1), piece(1, 1, 3, 2, 2)))
    // lengths: (0,1) = 1, (0,2) = 2, (1,2) = 1; total 4
    assertEquals(0.25, w.getValue(0 to 1), 1e-9)
    assertEquals(0.5, w.getValue(0 to 2), 1e-9)
    assertEquals(0.25, w.getValue(1 to 2), 1e-9)
    assertEquals(1.0, w.values.sum(), 1e-9)
  }

  @Test
  fun keysAreMinMaxAndSameRoleSeamsAreIgnored() {
    val w = touchWeights(layout(piece(0, 0, 1, 1, 3), piece(1, 0, 2, 1, 3), piece(2, 0, 3, 1, 1)))
    assertEquals(setOf(1 to 3), w.keys)
  }

  @Test
  fun diagonalEdgeSnappedOneNanometreApartStillTouches() {
    // A and B share a diagonal from (0, 0) to (4, 4) inches, but B's copy of the far end is one
    // nanometre off, as when each piece snaps its own vertices. C meets A along x = 4.
    val four = len(4)
    val zero = len(0)
    val off = Length(four.nanometres + 1)
    fun tri(role: Int, vararg p: Pair<Length, Length>) =
      piece(0, 0, 1, 1, role).copy(polygon = p.map { Point(it.first, it.second) })
    val a = tri(0, zero to zero, four to zero, four to four)
    val b = tri(1, zero to zero, off to four, zero to four)
    val c = tri(2, four to zero, len(8) to zero, four to four)
    val w = touchWeights(layout(a, b, c))
    val diagonal = 4 * kotlin.math.sqrt(2.0)
    assertEquals(setOf(0 to 1, 0 to 2), w.keys)
    assertEquals(diagonal / (diagonal + 4.0), w.getValue(0 to 1), 1e-4)
    assertEquals(4.0 / (diagonal + 4.0), w.getValue(0 to 2), 1e-4)
  }

  @Test
  fun noTouchingPairsGivesEmptyMap() {
    assertEquals(emptyMap(), touchWeights(layout(piece(0, 0, 1, 1, 0), piece(1, 0, 2, 1, 0))))
  }

  private companion object {
    const val UNIT = 25_400_000L
  }
}
