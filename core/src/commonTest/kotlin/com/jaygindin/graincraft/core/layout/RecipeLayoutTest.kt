package com.jaygindin.graincraft.core.layout

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Polygon
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.patterns.build
import com.jaygindin.graincraft.core.patterns.run
import com.jaygindin.graincraft.core.patterns.stripeRowHeights
import com.jaygindin.graincraft.core.readTestResource
import com.jaygindin.graincraft.core.recipe.Assembly
import com.jaygindin.graincraft.core.recipe.Part
import com.jaygindin.graincraft.core.recipe.Recipe
import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.SourceStrip
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RecipeLayoutTest {
  private val profile = ShopProfile()

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun recipeLayout(mode: GrainMode, target: Dimensions, pattern: PatternSpec): BoardLayout {
    val result = build(mode, target, pattern, profile)
    return layoutOf(run(result), result.actual)
  }

  private fun recipeLayout(design: BoardDesign) =
    recipeLayout(design.grainMode, design.finished, design.pattern)

  private val layoutA by lazy { recipeLayout(Examples.a) }
  private val layoutB by lazy { recipeLayout(Examples.b) }
  private val layoutC by lazy { recipeLayout(Examples.c) }

  private val Piece.minX
    get() = polygon.minOf { it.x }

  private val Piece.maxX
    get() = polygon.maxOf { it.x }

  private val Piece.minY
    get() = polygon.minOf { it.y }

  private val Piece.maxY
    get() = polygon.maxOf { it.y }

  private val Piece.width
    get() = maxY - minY

  private fun BoardLayout.row(x: Length): List<Piece> =
    pieces.filter { it.minX == x }.sortedBy { it.minY }

  private fun assertTiles(layout: BoardLayout) {
    val pieces = layout.pieces
    for (p in pieces) {
      assertEquals(4, p.polygon.size, "pieces are rectangles")
      assertTrue(p.minX >= Length.ZERO && p.maxX <= layout.size.length, "x in board: $p")
      assertTrue(p.minY >= Length.ZERO && p.maxY <= layout.size.width, "y in board: $p")
      assertTrue(p.maxX > p.minX && p.maxY > p.minY, "non-empty: $p")
    }
    val area = pieces.sumOf { (it.maxX - it.minX).nanometres * (it.maxY - it.minY).nanometres }
    assertEquals(layout.size.length.nanometres * layout.size.width.nanometres, area)
    val sorted = pieces.sortedBy { it.minX }
    for (i in sorted.indices) {
      var j = i + 1
      while (j < sorted.size && sorted[j].minX < sorted[i].maxX) {
        val a = sorted[i]
        val b = sorted[j]
        assertTrue(!(a.minY < b.maxY && b.minY < a.maxY), "pieces overlap: $a and $b")
        j++
      }
    }
  }

  /** The linear part of `t` after undoing `base`: what turns one row into another. */
  private fun relative(t: Affine2, base: Affine2): List<Double> =
    (base.inverse() * t).let { listOf(it.a, it.b, it.c, it.d) }

  private val halfTurn = listOf(-1.0, 0.0, 0.0, -1.0)
  private val noTurn = listOf(1.0, 0.0, 0.0, 1.0)

  private fun byFirstPoint(layout: BoardLayout) =
    layout.pieces.sortedWith(
      compareBy<Piece>({ it.polygon[0].x.nanometres }, { it.polygon[0].y.nanometres }),
    )

  @Test
  fun layoutsOfExamplesABAndCAreTheCapturedOnes() {
    for ((name, design) in listOf("a" to Examples.a, "b" to Examples.b, "c" to Examples.c)) {
      assertEquals(readTestResource("layouts/$name.txt"), recipeLayout(design).describe(), name)
    }
  }

  @Test
  fun unequalRowsAreEachMilledToTheTallest() {
    // Eleven rows fill 17" with heights a nanometre apart; every slice is cut to the tallest, so a
    // row ends up to a nanometre past where its own height would end it, under the next row.
    val design =
      Examples.b.copy(
        grainMode = GrainMode.END_GRAIN,
        finished = Examples.b.finished.copy(length = inch(17)),
      )
    val heights = stripeRowHeights(inch(17), inch(1, 1, 2))
    assertEquals(setOf(Length(39_254_546), Length(39_254_545)), heights.toSet())
    val starts = heights.runningFold(Length.ZERO) { x, h -> x + h }
    val layout = recipeLayout(design)
    assertEquals(11 * 7, layout.pieces.size)
    var past = 0
    for (p in layout.pieces) {
      val row = p.sliceIndex!!
      assertEquals(starts[row], p.minX, "$p")
      val over = (p.maxX - starts[row + 1]).nanometres
      assertTrue(over in 0..1, "$p")
      if (over == 1L) past++
    }
    assertTrue(past > 0, "the rows are unequal")
  }

  @Test
  fun piecesTileTheBoard() {
    assertEquals(Examples.a.finished, layoutA.size)
    assertTiles(layoutA)
    assertEquals(Examples.b.finished, layoutB.size)
    assertTiles(layoutB)
    assertEquals(Examples.c.finished, layoutC.size)
    assertTiles(layoutC)
  }

  @Test
  fun checkerboardAlternatesByHalfTurns() {
    val row0 = layoutA.row(Length.ZERO)
    val row1 = layoutA.row(inch(1, 1, 2))
    assertEquals(8, row0.size)
    assertEquals("black-walnut", row0[0].speciesId)
    assertEquals("hard-maple", row0[1].speciesId)
    assertEquals("hard-maple", row1[0].speciesId)
    val first = row0.associateBy { it.sourceStrip }
    val turns = halfTurns(layoutA.pieces)
    for ((i, p) in layoutA.pieces.withIndex()) {
      // Laying a slice down on its end face mirrors the strip's profile; that is physical.
      assertTrue(p.transform.mirrored, "piece $p")
      val turned = p.sliceIndex!! % 2 == 1
      val expected = if (turned) halfTurn else noTurn
      assertEquals(expected, relative(p.transform, first.getValue(p.sourceStrip).transform))
      assertEquals(turned, turns[i])
    }
    assertTrue(row1.all { it.sliceIndex == 1 })
    assertEquals(listOf("1B", "1B", "1B", "1B", "1A", "1A", "1A", "1A"), row1.map { it.panelName })
  }

  @Test
  fun sameStripSameSeed() {
    val row0 = layoutA.row(Length.ZERO)
    val row1 = layoutA.row(inch(1, 1, 2))
    val row2 = layoutA.row(inch(3))
    assertEquals(row0.map { it.sourceStrip }, row2.map { it.sourceStrip })
    assertEquals(row0.map { it.sourceStrip }.reversed(), row1.map { it.sourceStrip })
    assertEquals((0..7).toList(), row0.map { it.seedIndex })
    assertEquals((7 downTo 0).toList(), row1.map { it.seedIndex })
    assertEquals(listOf(0, 1, 0, 1, 0, 1, 0, 1), row0.map { it.woodRole })
    assertTrue(layoutA.pieces.all { it.role == StripRole.PLAIN })
  }

  @Test
  fun outerStripsAreTrimmedToFinishedWidth() {
    for (x in listOf(Length.ZERO, inch(1, 1, 2))) {
      val row = layoutA.row(x)
      assertEquals(inch(1, 1, 2), row.first().width)
      assertEquals(inch(1, 1, 2), row.last().width)
      assertEquals(Length.ZERO, row.first().minY)
      assertEquals(inch(12), row.last().maxY)
    }
  }

  @Test
  fun brickRowsShift() {
    val row0 = layoutC.row(Length.ZERO)
    val row1 = layoutC.row(inch(1, 1, 2))
    val row2 = layoutC.row(inch(1, 3, 4))
    fun mortarStarts(row: List<Piece>) = row.filter { it.role == StripRole.MORTAR }.map { it.minY }
    assertEquals(listOf(inch(1), inch(4, 1, 4), inch(7, 1, 2), inch(10, 3, 4)), mortarStarts(row0))
    assertEquals(listOf(inch(2, 5, 8), inch(5, 7, 8), inch(9, 1, 8)), mortarStarts(row2))
    val first = row0.associateBy { it.sourceStrip }
    for (p in row2) {
      val shift = first.getValue(p.sourceStrip).transform.inverse() * p.transform
      assertEquals(noTurn, listOf(shift.a, shift.b, shift.c, shift.d))
      // In strip coordinates the row's shift across the board runs along the strip's x.
      assertEquals(inch(1, 5, 8).nanometres.toDouble(), shift.tx)
    }
    assertTrue(row0.all { it.sliceIndex == 0 } && row2.all { it.sliceIndex == 1 })
    assertTrue(halfTurns(layoutC.pieces).none { it })
    assertEquals(inch(1), row0.first().width)
    assertEquals(inch(1), row0.last().width)

    assertTrue(row1.all { it.speciesId == "hard-maple" && it.sliceIndex == 0 })
    assertTrue(row1.all { it.role == StripRole.MORTAR && it.woodRole == 1 })
    assertTrue(row1.all { it.maxX - it.minX == inch(0, 1, 4) })
    assertEquals(Length.ZERO, row1.first().minY)
    assertEquals(inch(12), row1.last().maxY)
    assertEquals(listOf("MA", "MB"), row1.map { it.panelName })
    assertEquals(listOf(-1, -2), row1.map { it.seedIndex })
  }

  @Test
  fun brickSeedIsThePanelOnePosition() {
    val row0 = layoutC.row(Length.ZERO)
    assertEquals((0..8).toList(), row0.map { it.seedIndex })
    assertEquals(
      listOf("1A", "1A", "1A", "1A", "1B", "1B", "1B", "1B", "1B"),
      row0.map { it.panelName },
    )
    assertEquals(
      List(9) { if (it % 2 == 0) StripRole.BRICK else StripRole.MORTAR },
      row0.map { it.role },
    )
  }

  @Test
  fun fibreMatchesTheView() {
    assertTrue(layoutB.pieces.all { it.fibre == Fibre.X })
    assertTrue(layoutA.pieces.all { it.fibre == Fibre.Z })
    assertTrue(layoutC.pieces.all { it.fibre == Fibre.Z })
  }

  @Test
  fun edgeGrainRunsTheFullLength() {
    assertEquals(7, layoutB.pieces.size)
    assertTrue(layoutB.pieces.all { it.minX == Length.ZERO && it.maxX == inch(16) })
    assertTrue(layoutB.pieces.all { it.sliceIndex == null })
    assertTrue(halfTurns(layoutB.pieces).none { it })
    val across = layoutB.pieces.sortedBy { it.minY }
    assertEquals((0..6).toList(), across.map { it.seedIndex })
    assertTrue(layoutB.pieces.all { it.laminationIndex == 0 })
    // The strip's profile x runs across the board, from where it lies after the side trim.
    for (p in across) {
      assertEquals(noTurn, listOf(p.transform.a, p.transform.b, p.transform.c, p.transform.d))
      val lies = if (p.seedIndex == 0) Length.ZERO - profile.edgeTrimPerSide else p.minY
      assertEquals(lies.nanometres.toDouble(), p.transform.ty)
    }
  }

  @Test
  fun wideEdgeGrainStripIsLaminated() {
    val target = Dimensions(inch(16), inch(5, 1, 2), inch(1, 1, 4))
    val pattern =
      PatternSpec.Stripes(
        listOf(
          Strip("walnut", inch(1, 1, 2)),
          Strip("hard-maple", inch(2, 1, 2)),
          Strip("walnut", inch(1, 1, 2)),
        ),
      )
    val layout = recipeLayout(GrainMode.EDGE_GRAIN, target, pattern)
    assertTiles(layout)
    val wide = layout.pieces.filter { it.seedIndex == 1 }.sortedBy { it.minY }
    assertEquals(listOf(inch(1, 1, 4), inch(1, 1, 4)), wide.map { it.width })
    assertEquals(listOf(0, 1), wide.map { it.laminationIndex })
    assertEquals(inch(1, 1, 2), wide[0].minY)
    assertEquals(4, layout.pieces.size)
  }

  @Test
  fun outerStripIsLaminatedOnItsMilledWidth() {
    val target = Dimensions(inch(16), inch(5), inch(1, 1, 4))
    val pattern =
      PatternSpec.Stripes(
        listOf(
          Strip("walnut", inch(1, 3, 4)),
          Strip("hard-maple", inch(1, 1, 2)),
          Strip("walnut", inch(1, 3, 4)),
        ),
      )
    val layout = recipeLayout(GrainMode.EDGE_GRAIN, target, pattern)
    assertTiles(layout)
    val outer = layout.pieces.filter { it.seedIndex == 0 }.sortedBy { it.minY }
    assertEquals(listOf(0, 1), outer.map { it.laminationIndex })
    // The glue line is at half the milled width from the untrimmed edge: 15/16 - 1/8.
    assertEquals(inch(0, 13, 16), outer[0].maxY)
    assertEquals(inch(0, 13, 16), outer[1].minY)
    assertEquals(inch(1, 3, 4), outer[1].maxY)
    val last = layout.pieces.filter { it.seedIndex == 2 }.sortedBy { it.minY }
    assertEquals(listOf(0, 1), last.map { it.laminationIndex })
    assertEquals(inch(4, 3, 16), last[0].maxY)
    assertEquals(1, layout.pieces.count { it.seedIndex == 1 })
  }

  @Test
  fun oddLaminationGivesTheExtraNanometreToTheFirstHalf() {
    val target = Dimensions(inch(16), inch(4, 1, 64), inch(1, 1, 4))
    val pattern =
      PatternSpec.Stripes(listOf(Strip("walnut", inch(2)), Strip("cherry", inch(2, 1, 64))))
    val layout = recipeLayout(GrainMode.EDGE_GRAIN, target, pattern)
    assertTiles(layout)
    val milled = inch(2, 9, 64).nanometres
    assertEquals(1L, milled % 2)
    val cherry = layout.pieces.filter { it.seedIndex == 1 }.sortedBy { it.minY }
    assertEquals(listOf(0, 1), cherry.map { it.laminationIndex })
    assertEquals(inch(2), cherry[0].minY)
    assertEquals(Length((milled + 1) / 2), cherry[0].width)
    assertEquals(inch(2) + Length((milled + 1) / 2), cherry[1].minY)
  }

  private fun strip(id: Int) =
    SourceStrip(id, "cherry", Polygon.rect(0.0, 0.0, 1e7, 1e7), StripRole.PLAIN, 0, id)

  private fun faceRun(vararg shapes: Polygon, view: View = View.END_GRAIN_FACE): RecipeRun {
    val parts = shapes.mapIndexed { i, s -> Part(strip(i), s, Affine2.IDENTITY) }
    val board = Assembly("board", parts, Length(1))
    return RecipeRun(Recipe(emptyList(), "board", view), mapOf("board" to board))
  }

  @Test
  fun edgeGrainShowsOnlyThePartsReachingTheTop() {
    // A cross-section 3 mm wide and 2 mm thick: a full-height strip, then one strip on another.
    val tall = Polygon.rect(0.0, 0.0, 1e6, 2e6)
    val low = Polygon.rect(1e6, 0.0, 3e6, 1e6)
    val high = Polygon.rect(1e6, 1e6, 3e6, 2e6 - 1.0)
    val size = Dimensions(Length(5_000_000), Length(3_000_000), Length(2_000_000))
    val layout = layoutOf(faceRun(tall, low, high, view = View.EDGE_GRAIN_TOP), size)
    assertEquals(listOf(0, 2), layout.pieces.map { it.sourceStrip })
    assertEquals(listOf(Length(1_000_000), Length(2_000_000)), layout.pieces.map { it.width })
    assertTrue(layout.pieces.all { it.minX == Length.ZERO && it.maxX == size.length })
  }

  @Test
  fun piecesAreClippedToTheFace() {
    val over = Polygon.rect(-5e5, 0.0, 2e6, 1e6)
    val layout =
      layoutOf(faceRun(over), Dimensions(Length(1_000_000), Length(1_000_000), Length(1)))
    val piece = layout.pieces.single()
    assertEquals(listOf(Length.ZERO, Length(1_000_000)), listOf(piece.minX, piece.maxX))
  }

  @Test
  fun sharedVerticesSnapTheSameWay() {
    // Two triangles meeting on a diagonal whose shared corner is a hair off the nanometre grid.
    val c = Vec2(1e6 + 0.4999, 1e6 - 0.4999)
    val a = Polygon(listOf(Vec2(0.0, 0.0), Vec2(2e6, 0.0), c))
    val b = Polygon(listOf(Vec2(0.0, 0.0), c, Vec2(0.0, 2e6)))
    val layout =
      layoutOf(faceRun(a, b), Dimensions(Length(2_000_000), Length(2_000_000), Length(1)))
    val corner = Point(Length(1_000_000), Length(1_000_000))
    assertTrue(layout.pieces.all { corner in it.polygon }, "${layout.pieces}")
  }

  @Test
  fun piecesUnderASquareMicronAreDropped() {
    val under = Polygon.rect(0.0, 0.0, 999.0, 999.0)
    val square = Polygon.rect(2000.0, 0.0, 3000.0, 1000.0)
    val size = Dimensions(Length(3000), Length(1000), Length(1))
    val layout = layoutOf(faceRun(under, square), size)
    assertEquals(listOf(Length(2000)), layout.pieces.map { it.minX })
  }

  @Test
  fun polygonsStartAtTheLowestLeftmostCornerAndRunCounterClockwise() {
    val shape = Polygon(listOf(Vec2(5e6, 5e6), Vec2(0.0, 5e6), Vec2(0.0, 0.0), Vec2(5e6, 0.0)))
    val layout =
      layoutOf(faceRun(shape), Dimensions(Length(5_000_000), Length(5_000_000), Length(1)))
    val five = Length(5_000_000)
    assertEquals(
      listOf(
        Point(Length.ZERO, Length.ZERO),
        Point(five, Length.ZERO),
        Point(five, five),
        Point(Length.ZERO, five),
      ),
      layout.pieces.single().polygon,
    )
  }

  @Test
  fun faceGrainPiecesCarryFaceFrame() {
    val layout = recipeLayout(Examples.exampleG)
    val across = layout.pieces.sortedBy { it.minY }
    assertEquals(
      listOf(Length.ZERO to inch(3), inch(3) to inch(8), inch(8) to inch(11)),
      across.map { it.minY to it.maxY },
    )
    assertTrue(across.all { it.minX == Length.ZERO && it.maxX == inch(16) })
    assertTrue(across.all { it.fibre == Fibre.X })
    // Milled 13/16" and planed 1/32" off each face, so the top is 25/32" up the strip.
    val top = inch(0, 25, 32).nanometres.toDouble()
    val height = inch(0, 13, 16).nanometres.toDouble()
    val widths = listOf(inch(3, 1, 8), inch(5), inch(3, 1, 8)).map { it.nanometres.toDouble() }
    assertEquals(
      widths.zip(listOf(false, true, false)) { w, up -> FaceFrame(top, w, height, up) },
      across.map { it.face },
    )
  }

  @Test
  fun onlyFaceGrainPiecesHaveAFaceFrame() {
    assertTrue((layoutA.pieces + layoutB.pieces + layoutC.pieces).all { it.face == null })
  }

  @Test
  fun faceGrainStripWithoutAHeartSideFailsLoudly() {
    // strip() makes strips with no heart side, which a face-grain builder never writes.
    val shape = Polygon.rect(0.0, 0.0, 1e6, 1e6)
    val size = Dimensions(Length(5_000_000), Length(1_000_000), Length(1_000_000))
    val error =
      assertFailsWith<IllegalArgumentException> {
        layoutOf(faceRun(shape, view = View.FACE_GRAIN_TOP), size)
      }
    assertEquals("face-grain strip 0 has no heart side", error.message)
  }
}
