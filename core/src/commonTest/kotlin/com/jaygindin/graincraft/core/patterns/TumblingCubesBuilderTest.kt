package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.audit.IssueCode
import com.jaygindin.graincraft.core.audit.Severity
import com.jaygindin.graincraft.core.audit.audit
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.FlatteningMethod
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.fabrication.cutListOf
import com.jaygindin.graincraft.core.fabrication.formatBoardFeet
import com.jaygindin.graincraft.core.fabrication.lumber
import com.jaygindin.graincraft.core.geometry.Polygon
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.layout.Piece
import com.jaygindin.graincraft.core.layout.layoutOf
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.BevelRip
import com.jaygindin.graincraft.core.recipe.RecipeEngine
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.FlatteningTool
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.Nominal
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Worked example D, and the tumbling cubes builder's geometry, split, shop limits and bounds. */
class TumblingCubesBuilderTest {
  private val end = GrainMode.END_GRAIN
  private val walnut = "black-walnut"
  private val maple = "hard-maple"
  private val cherry = "american-cherry"
  private val sqrt3 = sqrt(3.0)
  private val kerf = inch(0, 1, 8)
  private val d = Examples.d

  private val result: BuildResult
    get() = build(d.grainMode, d.finished, d.pattern)

  private fun fitOf(pattern: PatternSpec, target: Dimensions = d.finished) =
    CubesFit(pattern as PatternSpec.TumblingCubes, target, ShopProfile())

  private fun cubes(edge: Length) = PatternSpec.TumblingCubes(maple, walnut, cherry, edge)

  private fun nm(inches: Double) = Length((inches * Length.NM_PER_INCH).roundToLong())

  /** Within [tolerance] nanometres: the test's own arithmetic rounds differently. */
  private fun assertNear(expected: Length, actual: Length, message: String, tolerance: Long = 1) {
    assertTrue(
      abs(expected.nanometres - actual.nanometres) <= tolerance,
      "$message: $expected vs $actual",
    )
  }

  @Test
  fun exampleD_fit() {
    val fit = fitOf(d.pattern)
    // N = round(15 / 1.5) = 10, h = 1-1/2, a = 2h/3 = 1.
    assertEquals(10, fit.rows)
    assertEquals(inch(1, 1, 2), fit.bandHeight)
    assertEquals(inch(1), fit.edge)
    // P = a·√3, rounded once to the nanometre.
    assertEquals(Length(43_994_091), fit.period)
    // n = ceil((12-1/4 + P/2) / P) = ceil(7.57) = 8.
    assertEquals(8, fit.periods)
    // The parallelogram stock is a·sin 60° thick; the fence moves a + k/cos 30° per strip.
    assertEquals(Length(21_997_045), fit.blankThickness)
    assertEquals(Length(29_066_174), fit.fenceAdvance)
    // Blank width 8a + 9k/cos 30° + a/2 + 1" left at the fence = 10.7990".
    assertNear(nm(8 + 9 * 0.125 * 2 / sqrt3 + 0.5 + 1), fit.blankWidth, "blank width")
    assertEquals(Length(274_295_568), fit.blankWidth)
    // The triangle blanks are a/2 + Δp/2 = 17/32 thick.
    assertEquals(inch(0, 17, 32), fit.triangleThickness)
    // Every other row moves P/2 = 0.8660"; every row covers (n − ½)·P = 12.990".
    assertNear(nm(sqrt3 / 2), fit.shift, "shift")
    assertNear(nm(7.5 * sqrt3), fit.coveredWidth, "covered width", tolerance = 1_000)
    assertTrue(fit.coveredWidth >= inch(12, 1, 4))
  }

  @Test
  fun exampleD_millsOneBlankPerFaceWoodAndSeventeenTriangleBlanks() {
    val fit = fitOf(d.pattern)
    val parts = result.recipe.mill().parts
    assertEquals(listOf(walnut, cherry, maple), parts.map { it.speciesId })
    val (left, right, top) = parts
    for (blank in listOf(left, right)) {
      // One blank ripped into 8 parallelograms, from 5/4 planed to 0.8660.
      assertEquals(1, blank.count)
      assertEquals(8, blank.strips.size)
      assertEquals(fit.blankWidth, blank.width)
      assertEquals(Length(21_997_045), blank.height)
      assertEquals(inch(19, 1, 2), blank.length)
      assertEquals(BevelRip(30.0, Length(29_066_174), stockOnEdge = false), blank.bevel)
      assertEquals(listOf("1A", "1B"), blank.panelNames)
    }
    // 8 down and 9 up triangles, each from its own blank P wide and 17/32 thick, stood on edge
    // with the blade rising P/2 through it.
    assertEquals(17, top.count)
    assertEquals(17, top.strips.size)
    assertEquals(Length(43_994_091), top.width)
    assertEquals(inch(0, 17, 32), top.height)
    assertEquals(inch(19, 1, 2), top.length)
    assertEquals(
      BevelRip(30.0, inch(0, 1, 32), stockOnEdge = true, depth = Length(21_997_046)),
      top.bevel,
    )
    // The blanks are the left (1) and right (2) roles, the triangles the top (0).
    assertEquals(
      listOf(1, 2, 0),
      parts.map { p -> p.strips.map { it.woodRole }.distinct().single() },
    )
  }

  @Test
  fun exampleD_bandIsTwoSubPanelsSplitBetweenPeriodsFourAndFive() {
    val recipe = result.recipe
    assertEquals(View.END_GRAIN_FACE, recipe.view)
    val band = recipe.glue("1")
    assertEquals(ArrangeRule.PANEL, band.rule)
    // n + 1 up triangles, n down, n left and n right.
    assertEquals(33, band.placements.size)
    val split = recipe.stepsOf<Step.Split>().single()
    assertEquals(listOf("1A", "1B"), split.names)
    // Period j holds L_j, R_j, Down_j and Up_j; the first also holds the extra up triangle.
    assertEquals(listOf((0..16).toList(), (17..32).toList()), split.groups)
    val assemblies = run(result).assemblies
    // H1 = h + Δp = 1-9/16, and the band is (n + 1)·P = 15.588" across, over the 12" limit.
    val whole = assemblies.getValue("1").parts.map { it.shape.bounds() }
    fun across(lo: Double, hi: Double) = Length((hi - lo).roundToLong())
    assertNear(inch(1, 9, 16), across(whole.minOf { it.y0 }, whole.maxOf { it.y1 }), "H1")
    assertNear(nm(9 * sqrt3), across(whole.minOf { it.x0 }, whole.maxOf { it.x1 }), "band", 10)
    // Sub-panel 1A is (4 + 1)·P wide with the extra triangle, 1B (4 + ½)·P with its zigzag edge.
    val widths =
      split.groups.map { group ->
        val b =
          group
            .map { band.placements[it] }
            .flatMap { p ->
              assemblies.getValue(p.assembly).parts.map {
                it.shape.transformed(p.transform).bounds()
              }
            }
        Length((b.maxOf { it.x1 } - b.minOf { it.x0 }).roundToLong())
      }
    assertNear(nm(5 * sqrt3), widths[0], "1A", tolerance = 10)
    assertNear(nm(4.5 * sqrt3), widths[1], "1B", tolerance = 10)
    for (name in listOf("1A", "1B")) {
      val flatten = recipe.flatten(name)
      assertEquals(inch(1, 1, 2), flatten.to)
      assertEquals(inch(0, 1, 16), flatten.allowance)
      assertEquals(FlatteningTool.PLANER, flatten.tool.tool)
      // t = T + Δf = 1-5/8, N_s = 10, cut 1-1/2 deep.
      assertEquals(
        Step.Crosscut(name, 10, inch(1, 5, 8), kerf, List(10) { "$name/$it" }, inch(1, 1, 2)),
        recipe.crosscut(name),
      )
    }
  }

  @Test
  fun exampleD_everyOtherRowIsShiftedHalfAPeriod() {
    val recipe = result.recipe
    val glue = recipe.glue(BOARD)
    assertEquals(ArrangeRule.BANDS_SHIFTED_HALF, glue.rule)
    assertEquals(
      List(10) { listOf("1A/$it", "1B/$it") }.flatten(),
      glue.placements.map { it.assembly },
    )
    val first = glue.placements.first().transform.ty
    glue.placements.forEachIndexed { i, p ->
      val row = i / 2
      assertEquals(inch(1, 1, 2).nanometres * row.toDouble(), p.transform.tx, "row $row")
      val expected = if (row % 2 == 1) 21_997_045.5 else 0.0
      assertEquals(expected, p.transform.ty - first, 1.0, "row $row shift")
    }
    val steps = recipe.steps
    assertEquals(
      Step.FlattenEndGrain(BOARD, FlatteningMethod.ROUTER_SLED, inch(0, 1, 8)),
      steps[steps.size - 2],
    )
    val trim = steps.last() as Step.Trim
    assertTrue(!trim.ends)
    assertEquals(inch(15).nanometres.toDouble(), trim.keep.x1 - trim.keep.x0)
    assertEquals(inch(12).nanometres.toDouble(), trim.keep.y1 - trim.keep.y0)
    assertEquals(inch(1, 1, 2), run(result).assemblies.getValue(BOARD).length)
  }

  @Test
  fun exampleD_cutPartsAndLumber() {
    val profile = ShopProfile()
    val parts = cutListOf(result.recipe, profile)
    val (left, right, top) = parts
    for (blank in listOf(left, right)) {
      assertEquals(Nominal.FIVE_QUARTER, blank.stock, "$blank")
      assertEquals(Length(21_997_045), blank.fromThickness)
      assertEquals(fitOf(d.pattern).blankWidth, blank.ripWidth)
    }
    // 8/4 planed to P and ripped 17/32 costs less than 4/4 ripped P wide.
    assertEquals(Nominal.EIGHT_QUARTER, top.stock)
    assertEquals(Length(43_994_091), top.fromThickness)
    assertEquals(inch(0, 17, 32), top.ripWidth)
    val lumber = lumber(parts, profile)
    val (w, c, m) = lumber.bySpecies.map { it.boardFeet }
    assertEquals(listOf(walnut, cherry, maple), lumber.bySpecies.map { it.speciesId })
    // 1.25 × (10.7990 + 0.125) × 19.5 / 144 × 1.3, and 17 × 2 × (17/32 + 1/8) × 19.5 / 144 × 1.3.
    assertEquals(2.403857, w, 1e-6)
    assertEquals(2.403857, c, 1e-6)
    assertEquals(3.927930, m, 1e-6)
    assertEquals(8.735644, lumber.total, 1e-6)
    assertEquals(
      listOf("2.4 BF", "2.4 BF", "3.9 BF", "8.7 BF"),
      listOf(w, c, m, lumber.total).map(::formatBoardFeet),
    )
  }

  @Test
  fun rolesAreTopLeftAndRightFromLightestToDarkest() {
    assertEquals(
      listOf(
        WoodRole("Top", RoleKind.LIGHTEST),
        WoodRole("Left", RoleKind.MIDDLE),
        WoodRole("Right", RoleKind.DARKEST),
      ),
      result.roles,
    )
  }

  @Test
  fun topFaceHasGlueLineBetweenTwoMaplePieces() {
    val r = result
    val layout = layoutOf(run(r), r.actual)
    val period = 43_994_091L
    val tops = layout.pieces.filter { it.speciesId == maple }
    var faces = 0
    for (row in 1 until 10) {
      val seam = inch(1, 1, 2).nanometres * row
      val below = tops.flatMap { p -> seamEdges(p, seam).map { it to p } }
      for ((edge, piece) in below.filter { (_, p) -> centreX(p) < seam }) {
        if (abs(edge.second - edge.first - period) > 1_000) continue
        val other = below.single { (e, p) -> centreX(p) > seam && near(e, edge) }.second
        assertTrue(other.sourceStrip != piece.sourceStrip, "row $row: one strip on both sides")
        assertTrue(other.seedIndex != piece.seedIndex, "row $row: one texture on both sides")
        faces++
      }
    }
    // Seven whole top faces lie along each of the nine seams, inside the trimmed sides.
    assertTrue(faces >= 9 * 6, "$faces whole top faces")
  }

  private fun near(a: Pair<Long, Long>, b: Pair<Long, Long>) =
    abs(a.first - b.first) <= 1_000 && abs(a.second - b.second) <= 1_000

  private fun centreX(p: Piece) = p.polygon.sumOf { it.x.nanometres } / p.polygon.size

  /** The (from y, to y) of each edge of [p] lying on the line x = [x]. */
  private fun seamEdges(p: Piece, x: Long): List<Pair<Long, Long>> =
    p.polygon.indices.mapNotNull { i ->
      val a = p.polygon[i]
      val b = p.polygon[(i + 1) % p.polygon.size]
      if (abs(a.x.nanometres - x) <= 1 && abs(b.x.nanometres - x) <= 1) {
        minOf(a.y, b.y).nanometres to maxOf(a.y, b.y).nanometres
      } else null
    }

  @Test
  fun layoutTiles() {
    val boards =
      listOf(
        d.finished to inch(1),
        dims(inch(13), inch(10, 3, 8)) to inch(1, 1, 4),
        dims(inch(12), inch(9)) to inch(0, 1, 2),
        dims(inch(20), inch(16)) to inch(2),
      )
    for ((target, edge) in boards) {
      val r = build(end, target, cubes(edge))
      val layout = layoutOf(run(r), r.actual)
      val l = r.actual.length.nanometres
      val w = r.actual.width.nanometres
      val polygons =
        layout.pieces.map { p ->
          assertTrue(p.polygon.all { it.x.nanometres in 0..l && it.y.nanometres in 0..w }, "$p")
          Polygon(p.polygon.map { Vec2(it.x.nanometres.toDouble(), it.y.nanometres.toDouble()) })
        }
      assertEquals(l.toDouble() * w, polygons.sumOf { it.area() }, 1e-6 * l * w, "$target")
      val bounds = polygons.map { it.bounds() }
      val order = polygons.indices.sortedBy { bounds[it].x0 }
      for ((k, i) in order.withIndex()) {
        for (j in order.drop(k + 1).takeWhile { bounds[it].x0 < bounds[i].x1 }) {
          // Rows a nanometre shorter than their slices overlap by a nanometre along their seam,
          // so the overlap is measured as the engine does, by its thickness along the longer side.
          val overlap = polygons[i].intersectionArea(polygons[j])
          val side = maxOf(bounds[i].x1 - bounds[i].x0, bounds[i].y1 - bounds[i].y0)
          assertTrue(overlap < 1_000 * side, "$target: pieces $i and $j overlap by $overlap nm²")
        }
      }
      assertEquals(setOf(maple, walnut, cherry), layout.pieces.map { it.speciesId }.toSet())
    }
  }

  @Test
  fun trimmedSidePiecesAreEdgeSliversNotThinStrips() {
    // At 24 × 20 the side trim cuts some hexagons' pieces down to 0.020" and 0.041" across.
    val r = build(end, dims(inch(24), inch(20)), d.pattern)
    val issues = audit(end, r.actual, run(r), Woods(emptyList()), Examples.fmt)
    assertTrue(issues.none { it.code == IssueCode.STRIP_TOO_THIN }, "$issues")
    val sliver = issues.single { it.code == IssueCode.EDGE_SLIVER }
    assertEquals(Severity.INFO, sliver.severity)
    assertEquals("The trim leaves thin pieces at the board's sides.", sliver.title)
    assertEquals(
      """At a trimmed side, the pattern leaves pieces less than 1/8" across (the narrowest is """ +
        "1/64\" (0.020\")). A sliver that thin can chip out or come loose; a slightly different " +
        "board size or pattern size moves it.",
      sliver.detail,
    )
    // Example D's own size lines the hexagons up with its sides.
    val own = audit(end, result.actual, run(result), Woods(emptyList()), Examples.fmt)
    assertTrue(own.none { it.code == IssueCode.EDGE_SLIVER }, "$own")
  }

  @Test
  fun tiltOverMaxFails() {
    val profile = ShopProfile(maxBladeTiltDegrees = 20.0)
    assertEquals(
      BuildOutcome.Failed(
        CompileError.BladeTiltTooSteep("bevel-ripping the black-walnut blanks", 30.0, 20.0),
      ),
      outcome(end, d.finished, d.pattern, profile),
    )
  }

  @Test
  fun edgeIsHalfToTwoInches() {
    val range = CompileError.OutOfRange("targetEdge", inch(0, 1, 2), inch(2))
    assertEquals(range, buildError(end, d.finished, cubes(inch(0, 15, 32))))
    assertEquals(range, buildError(end, d.finished, cubes(inch(2, 1, 32))))
    assertEquals(
      CompileError.NonPositiveDimension("targetEdge"),
      buildError(end, d.finished, cubes(Length.ZERO)),
    )
    run(build(end, d.finished, cubes(inch(0, 1, 2))))
    run(build(end, d.finished, cubes(inch(2))))
  }

  @Test
  fun fittedEdgeStaysWithinTheBounds() {
    // round(7 / 3) = 2 rows would make 3-1/2" bands and a 2.33" edge, so the fit takes 3.
    val long = fitOf(cubes(inch(2)), dims(inch(7), inch(8)))
    assertEquals(3, long.rows)
    assertTrue(long.edge <= inch(2), "${long.edge}")
    run(build(end, dims(inch(7), inch(8)), cubes(inch(2))))
    // round(6-3/8 / 3/4) = 9 rows would make a 0.472" edge, so the fit takes 8.
    val short = fitOf(cubes(inch(0, 1, 2)), dims(inch(6, 3, 8), inch(8)))
    assertEquals(8, short.rows)
    assertTrue(short.edge >= inch(0, 1, 2), "${short.edge}")
  }

  @Test
  fun cubesInEdgeGrainFail() {
    assertEquals(
      CompileError.PatternNotAllowedInGrain(GrainMode.EDGE_GRAIN),
      buildError(GrainMode.EDGE_GRAIN, d.finished, d.pattern),
    )
  }

  @Test
  fun shortBoardsMillToTheMinimumLength() {
    // Four rows of 1-5/8 + 1/8 and the 2" end trim make 9", under the 12" minimum.
    val r = build(end, dims(inch(6), inch(6)), cubes(inch(1)))
    assertEquals(4, r.recipe.crosscut("1").count)
    assertTrue(r.recipe.mill().parts.all { it.length == inch(12) })
    run(r)
  }

  @Test
  fun largestCubesUnderGuard() {
    // The smallest cubes on the largest board: 48 rows of 29 periods, 117 pieces to a band.
    val r = build(end, dims(inch(36), inch(24)), cubes(inch(0, 1, 2)))
    val fit = fitOf(cubes(inch(0, 1, 2)), dims(inch(36), inch(24)))
    assertEquals(48, fit.rows)
    assertEquals(29, fit.periods)
    val total = run(r).assemblies.values.sumOf { it.parts.size }
    assertTrue(total < RecipeEngine.MAX_PARTS, "$total parts")
    // The largest cubes on the largest board need the deepest cuts, all within the default shop.
    run(build(end, dims(inch(36), inch(24)), cubes(inch(2))))
  }
}
