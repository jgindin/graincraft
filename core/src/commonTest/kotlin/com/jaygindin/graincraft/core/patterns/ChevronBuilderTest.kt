package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.audit.IssueCode
import com.jaygindin.graincraft.core.audit.Severity
import com.jaygindin.graincraft.core.audit.audit
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.FlatteningMethod
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.fabrication.cutListOf
import com.jaygindin.graincraft.core.fabrication.formatBoardFeet
import com.jaygindin.graincraft.core.fabrication.lumber
import com.jaygindin.graincraft.core.geometry.Polygon
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.layout.BoardLayout
import com.jaygindin.graincraft.core.layout.layoutOf
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.FlatteningTool
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.Nominal
import com.jaygindin.graincraft.core.units.sum
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Worked examples E (45°) and E2 (30°), and the chevron builder's geometry and bounds. */
class ChevronBuilderTest {
  private val end = GrainMode.END_GRAIN
  private val walnut = "black-walnut"
  private val maple = "hard-maple"
  private val half = inch(0, 1, 2)
  private val kerf = inch(0, 1, 8)
  private val sqrt2 = sqrt(2.0)
  private val sqrt3 = sqrt(3.0)

  private val e: BuildResult
    get() = build(Examples.e.grainMode, Examples.e.finished, Examples.e.pattern)

  private val e2: BuildResult
    get() = build(Examples.e2.grainMode, Examples.e2.finished, Examples.e2.pattern)

  private fun fitOf(design: BoardDesign) =
    ChevronFit(design.pattern as PatternSpec.Chevron, design.finished, ShopProfile())

  private fun chevron(
    angle: Int,
    strips: List<Length> = listOf(half, half),
    column: Length = inch(1, 1, 2),
  ) = PatternSpec.Chevron(strips.mapIndexed { i, w -> Strip("s$i", w) }, column, angle)

  private fun nm(inches: Double) = Length((inches * Length.NM_PER_INCH).roundToLong())

  /** Within a nanometre: the test's own arithmetic rounds once more than the builder's. */
  private fun assertNear(expected: Length, actual: Length, message: String = "") {
    assertTrue(abs(expected.nanometres - actual.nanometres) <= 1, "$message: $expected vs $actual")
  }

  @Test
  fun exampleE_fit() {
    val fit = fitOf(Examples.e)
    // K = 12 / 1-1/2 = 8 columns of 1-1/2, the outer two ripped 1-5/8.
    assertEquals(8, fit.columns)
    assertEquals(
      listOf(inch(1, 5, 8)) + List(6) { inch(1, 1, 2) } + listOf(inch(1, 5, 8)),
      fit.columnWidths,
    )
    // m = 1, so r = s = p = 1, exactly.
    assertEquals(1, fit.periodsPerRow)
    assertEquals(inch(1), fit.rowHeight)
    assertEquals(inch(1), fit.shift)
    // W1 = 1 + (12.25 + 9 × 1/8)·√2 = 19.9151, rounded up to 40 strips, 20".
    assertNear(nm(1 + 13.375 * sqrt2), fit.requiredWidth, "W1")
    assertEquals(40, fit.panelStrips.size)
    assertEquals(inch(20), fit.panelStrips.map { it.width }.sum())
    // N = ceil((16.25 + 1.625 + √2)·cos 45° / 1) = 14; the columns are 14·√2 = 19.799" long.
    assertEquals(14, fit.rows)
    assertNear(nm(14 * sqrt2), fit.columnLength, "column length")
  }

  @Test
  fun exampleE_panelOneIsTwoSubPanelsOfTwentyStrips() {
    val recipe = e.recipe
    assertEquals(View.END_GRAIN_FACE, recipe.view)
    val strips = recipe.panelStrips("1")
    assertEquals(List(40) { if (it % 2 == 0) walnut else maple }, strips.map { it.speciesId })
    assertTrue(strips.all { it.width == half })
    assertEquals((0..39).toList(), strips.map { it.seedIndex })
    assertEquals(
      Step.Split("1", listOf((0..19).toList(), (20..39).toList()), listOf("1A", "1B")),
      recipe.stepsOf<Step.Split>().single(),
    )
    // H1 = r + 1/16 = 1-1/16; L1 = 14 × (1-3/4 + 1/8) + 2 = 28-1/4.
    val parts = recipe.mill().parts
    assertEquals(listOf(walnut to 20, maple to 20), parts.map { it.speciesId to it.count })
    assertTrue(parts.all { it.height == inch(1, 1, 16) && it.length == inch(28, 1, 4) })
    for (name in listOf("1A", "1B")) {
      val flatten = recipe.flatten(name)
      assertEquals(inch(1), flatten.to)
      assertEquals(FlatteningTool.PLANER, flatten.tool.tool)
      // t1 = T + 2Δf = 1-3/4, cut 1" deep.
      assertEquals(
        Step.Crosscut(name, 14, inch(1, 3, 4), kerf, List(14) { "$name/$it" }, inch(1)),
        recipe.crosscut(name),
      )
    }
  }

  @Test
  fun exampleE_staircaseShiftsEachRowOneInch() {
    val recipe = e.recipe
    val stair = recipe.glue("2")
    assertEquals(ArrangeRule.STAIRCASE, stair.rule)
    assertEquals(28, stair.placements.size)
    stair.placements.forEachIndexed { i, p ->
      val row = i / 2
      assertEquals(listOf("1A/$row", "1B/$row")[i % 2], p.assembly)
      val (dx, dy) = assertTranslation(p.transform, "row $row")
      assertEquals(inch(1) * row to inch(1) * row, dx to dy, "row $row")
    }
    // Flattened on both faces, 1/16 from each, so 1-3/4 becomes 1-5/8 before ripping.
    assertEquals(
      Step.FlattenEndGrain("2", FlatteningMethod.ROUTER_SLED, inch(0, 1, 16), bothFaces = true),
      recipe.stepsOf<Step.FlattenEndGrain>().first(),
    )
    assertEquals(inch(1, 5, 8), run(e).assemblies.getValue("2").length)
  }

  @Test
  fun exampleE_ripsTheStaircaseIntoEightColumns() {
    val r = e
    val rip = r.recipe.stepsOf<Step.RipAssembly>().single()
    assertEquals("2", rip.from)
    assertEquals(kerf, rip.kerf)
    assertEquals(inch(1, 5, 8), rip.depth)
    // The jointing cut, seven rips between columns and the cut off the far stepped edge.
    assertEquals(9, rip.lines.size)
    assertEquals(listOf("2/edge") + List(8) { "2/$it" } + listOf("2/far-edge"), rip.names)
    // Every line runs along the staircase, up one inch for each inch across.
    for (line in rip.lines) assertTrue(abs(abs(line.direction.x) - abs(line.direction.y)) < 1e-9)
    val assemblies = run(r).assemblies
    val widths =
      (0 until 8).map { j -> columnWidth(assemblies.getValue("2/$j").parts.map { it.shape }) }
    for ((expected, actual) in fitOf(Examples.e).columnWidths.zip(widths)) {
      assertNear(expected, actual, "column width")
    }
  }

  /** A column's width across the staircase, the direction (1, −1)/√2 at 45°. */
  private fun columnWidth(shapes: List<Polygon>): Length {
    val across = shapes.flatMap { it.points }.map { (it.x - it.y) / sqrt2 }
    return Length((across.max() - across.min()).roundToLong())
  }

  @Test
  fun exampleE_columnsAreMirroredAndSlidWithinOneRepeat() {
    val r = e
    val glue = r.recipe.glue(BOARD)
    assertEquals(ArrangeRule.COLUMNS_MIRRORED_AND_SLID, glue.rule)
    assertEquals(List(8) { "2/$it" }, glue.placements.map { it.assembly })
    assertEquals(List(8) { it % 2 == 1 }, glue.placements.map { it.transform.mirrored })
    val slides = glue.slides
    assertEquals(8, slides.size)
    assertEquals(Length.ZERO, slides.first())
    // Every slide is in [0, p·√2) = [0, 1.4142").
    assertTrue(
      slides.all { it >= Length.ZERO && it.nanometres < sqrt2 * Length.NM_PER_INCH },
      "$slides",
    )
    // Column 2 starts 1-3/4 further across than column 1, which moves its crossings 1-3/4·(1 + 1)
    // along: 3-1/2 less two repeats of √2.
    assertNear(nm(3.5 - 2 * sqrt2), slides[1], "slide of column 2")
    assertEquals(fitOf(Examples.e).slides, slides)
    val steps = r.recipe.steps
    assertEquals(
      Step.FlattenEndGrain(BOARD, FlatteningMethod.ROUTER_SLED, inch(0, 1, 8)),
      steps[steps.size - 2],
    )
    val trim = steps.last() as Step.Trim
    assertTrue(trim.ends)
    assertEquals(16.0, (trim.keep.x1 - trim.keep.x0) / Length.NM_PER_INCH, 1e-9)
    assertEquals(inch(0, 1, 8).nanometres.toDouble(), trim.keep.y0)
    assertEquals(inch(12, 1, 8).nanometres.toDouble(), trim.keep.y1)
  }

  @Test
  fun exampleE_cutPartsAndLumber() {
    val profile = ShopProfile()
    val parts = cutListOf(e.recipe, profile)
    assertEquals(listOf(walnut, maple), parts.map { it.speciesId })
    for (part in parts) {
      assertEquals(20, part.count)
      assertEquals(Nominal.FIVE_QUARTER, part.stock, "$part")
      assertEquals(inch(1, 1, 16), part.fromThickness, "$part")
      assertEquals(half, part.ripWidth, "$part")
      assertEquals(inch(28, 1, 4), part.length, "$part")
    }
    val lumber = lumber(parts, profile)
    val (w, m) = lumber.bySpecies.map { it.boardFeet }
    assertEquals(3.984918, w, 1e-6)
    assertEquals(3.984918, m, 1e-6)
    assertEquals(
      listOf("4.0 BF", "4.0 BF", "8.0 BF"),
      listOf(w, m, lumber.total).map(::formatBoardFeet),
    )
  }

  @Test
  fun exampleE2_fit() {
    val fit = fitOf(Examples.e2)
    assertEquals(8, fit.columns)
    // m = 1: r = 1 / tan 30° = √3", rounded once; s = 1 exactly.
    assertEquals(1, fit.periodsPerRow)
    assertEquals(Length(43_994_091), fit.rowHeight)
    assertEquals(inch(1), fit.shift)
    // W1 = 1 + 13.375 / cos 30° = 16.4441, rounded up to 33 strips, 16-1/2.
    assertNear(nm(1 + 13.375 * 2 / sqrt3), fit.requiredWidth, "W1")
    assertEquals(33, fit.panelStrips.size)
    assertEquals(inch(16, 1, 2), fit.panelStrips.map { it.width }.sum())
    // The angled end costs c_outer·tan 30° = 0.9382: N = ceil((16.25 + 0.9382 + 2)·cos 30° / √3)
    // = ceil(9.594) = 10, and the columns are 10·√3/cos 30° = 20" long.
    assertEquals(10, fit.rows)
    assertNear(Length(508_000_004), fit.columnLength, "column length")
  }

  @Test
  fun exampleE2_panelOneHasWalnutFirstAndLastAndIsSplitAtTheCrosscut() {
    val recipe = e2.recipe
    val strips = recipe.panelStrips("1")
    assertEquals(List(33) { if (it % 2 == 0) walnut else maple }, strips.map { it.speciesId })
    val split = recipe.stepsOf<Step.Split>().single()
    assertEquals(listOf("1A", "1B"), split.names)
    assertEquals(listOf(16, 17), split.groups.map { it.size })
    // H1 = √3 + 1/16 = 1.7946, over 8/4's 1-3/4, so the strips are 1/2 thick from 4/4.
    val h1 = Length(43_994_091) + inch(0, 1, 16)
    assertTrue(recipe.mill().parts.all { it.height == h1 && it.length == inch(20, 3, 4) })
    assertEquals(10, recipe.crosscut("1A").count)
    val profile = ShopProfile()
    val parts = cutListOf(recipe, profile)
    assertEquals(listOf(walnut to 17, maple to 16), parts.map { it.speciesId to it.count })
    for (part in parts) {
      assertEquals(Nominal.FOUR_QUARTER, part.stock, "$part")
      assertEquals(half, part.fromThickness, "$part")
      assertEquals(h1, part.ripWidth, "$part")
    }
    val lumber = lumber(parts, profile)
    val (w, m) = lumber.bySpecies.map { it.boardFeet }
    // 17 × 1 × (1.7946 + 0.125) × 20.75 / 144 × 1.3 and 16 × the same.
    assertEquals(6.112903, w, 1e-6)
    assertEquals(5.753320, m, 1e-6)
    assertEquals(
      listOf("6.1 BF", "5.8 BF", "11.9 BF"),
      listOf(w, m, lumber.total).map(::formatBoardFeet),
    )
  }

  @Test
  fun exampleE2_slidesAreWithinTwoInches() {
    val slides = e2.recipe.glue(BOARD).slides
    assertEquals(Length.ZERO, slides.first())
    assertTrue(slides.all { it >= Length.ZERO && it < inch(2) }, "$slides")
    // Column 2's crossings move 1-3/4·(cot 30° + tan 30°) = 7/√3 along: one 2" repeat less.
    assertNear(nm(7 / sqrt3 - 4), slides[1], "slide of column 2")
  }

  @Test
  fun stripesMeetAtEverySeam() {
    for (angle in listOf(30, 37, 45, 60)) {
      val r = build(end, Examples.e.finished, chevron(angle))
      val layout = layoutOf(run(r), r.actual)
      val widths = ChevronFit(chevron(angle), Examples.e.finished, ShopProfile()).columnWidths
      var seam = Length.ZERO - inch(0, 1, 8)
      for (j in 1 until widths.size) {
        seam += widths[j - 1]
        val below = seamRuns(layout, seam.nanometres, below = true)
        val above = seamRuns(layout, seam.nanometres, below = false)
        assertEquals(below.map { it.first }, above.map { it.first }, "$angle° seam $j species")
        assertTrue(below.size > 2, "$angle° seam $j crosses stripes")
        for ((b, a) in below.zip(above).drop(1)) {
          assertTrue(
            abs(b.second - a.second) <= 1_000,
            "$angle° seam $j: ${b.second} vs ${a.second}",
          )
        }
      }
    }
  }

  /**
   * The species along the seam at `y` on one side of it, as (species, from x), merging pieces of
   * one species that meet, so each run starts at a stripe boundary.
   */
  private fun seamRuns(layout: BoardLayout, y: Long, below: Boolean): List<Pair<String, Long>> {
    val edges =
      layout.pieces
        .filter { p ->
          (p.polygon.sumOf { it.y.nanometres.toDouble() } / p.polygon.size < y) == below
        }
        .flatMap { p ->
          p.polygon.indices.mapNotNull { i ->
            val a = p.polygon[i]
            val b = p.polygon[(i + 1) % p.polygon.size]
            val on = abs(a.y.nanometres - y) <= 1 && abs(b.y.nanometres - y) <= 1 && a.x != b.x
            if (on) Triple(p.speciesId, minOf(a.x, b.x).nanometres, maxOf(a.x, b.x).nanometres)
            else null
          }
        }
        .sortedBy { it.second }
    val runs = mutableListOf<Pair<String, Long>>()
    var reach = 0L
    for ((species, x0, x1) in edges) {
      assertTrue(abs(x0 - reach) <= 1_000, "the seam at $y is covered without gaps at $x0")
      if (runs.lastOrNull()?.first != species) runs += species to x0
      reach = x1
    }
    assertTrue(
      abs(layout.size.length.nanometres - reach) <= 1_000,
      "the seam at $y runs to the end",
    )
    return runs
  }

  @Test
  fun layoutTiles() {
    for (angle in listOf(30, 45, 60)) {
      val r = build(end, Examples.e.finished, chevron(angle))
      val layout = layoutOf(run(r), r.actual)
      val l = r.actual.length.nanometres
      val w = r.actual.width.nanometres
      val polygons =
        layout.pieces.map { p ->
          assertTrue(p.polygon.all { it.x.nanometres in 0..l && it.y.nanometres in 0..w }, "$p")
          Polygon(p.polygon.map { Vec2(it.x.nanometres.toDouble(), it.y.nanometres.toDouble()) })
        }
      val area = polygons.sumOf { it.area() }
      assertEquals(l.toDouble() * w, area, 1e-6 * l * w, "$angle°")
      val bounds = polygons.map { it.bounds() }
      val order = polygons.indices.sortedBy { bounds[it].x0 }
      for ((k, i) in order.withIndex()) {
        for (j in order.drop(k + 1).takeWhile { bounds[it].x0 < bounds[i].x1 }) {
          val overlap = polygons[i].intersectionArea(polygons[j])
          assertTrue(overlap < 1e6, "$angle°: pieces $i and $j overlap by $overlap nm²")
        }
      }
    }
  }

  @Test
  fun exampleE_warnsToLetTheStaircaseCure() {
    val r = e
    val issues = audit(end, r.actual, run(r), Woods(emptyList()), Examples.fmt)
    assertEquals(Severity.INFO, issues.single { it.code == IssueCode.TWO_GENERATION_CURE }.severity)
  }

  @Test
  fun rolesAreTheStripesWoodsInOrder() {
    assertEquals(
      listOf(WoodRole("Wood 1", RoleKind.MAIN), WoodRole("Wood 2", RoleKind.MAIN)),
      e.roles,
    )
    val accent =
      PatternSpec.Chevron(
        listOf(Strip("a", inch(1)), Strip("b", inch(0, 1, 4)), Strip("a", inch(1))),
        inch(1, 1, 2),
      )
    assertEquals(
      listOf(RoleKind.MAIN, RoleKind.ACCENT),
      build(end, Examples.e.finished, accent).roles.map { it.kind },
    )
  }

  @Test
  fun rowOverCutDepthFails() {
    // A 3" period at 30° needs rows 3·√3 = 5.196" deep, past the saw's 3".
    assertEquals(
      BuildOutcome.Failed(
        CompileError.CutTooDeep("crosscutting panel 1A into slices", Length(131_982_272), inch(3)),
      ),
      outcome(end, Examples.e.finished, chevron(30, listOf(inch(1, 1, 2), inch(1, 1, 2)))),
    )
  }

  @Test
  fun angleIsThirtyToSixtyDegrees() {
    val target = Examples.e.finished
    val range = CompileError.AngleOutOfRange(30, 60)
    assertEquals(range, buildError(end, target, chevron(29)))
    assertEquals(range, buildError(end, target, chevron(61)))
    run(build(end, target, chevron(30)))
    run(build(end, target, chevron(60)))
  }

  @Test
  fun columnIsHalfToFourInches() {
    val target = Examples.e.finished
    val range = CompileError.OutOfRange("targetColumn", half, inch(4))
    assertEquals(range, buildError(end, target, chevron(45, column = inch(0, 7, 16))))
    assertEquals(range, buildError(end, target, chevron(45, column = inch(4, 1, 16))))
    assertEquals(
      CompileError.NonPositiveDimension("targetColumn"),
      buildError(end, target, chevron(45, column = Length.ZERO)),
    )
    run(build(end, target, chevron(45, column = half)))
    run(build(end, target, chevron(45, column = inch(4))))
  }

  @Test
  fun stripesAreTwoToEightOfAtLeastAnEighth() {
    val target = Examples.e.finished
    val count = CompileError.StripeCount(2, 8)
    assertEquals(count, buildError(end, target, chevron(45, listOf(half))))
    assertEquals(count, buildError(end, target, chevron(45, List(9) { inch(0, 1, 4) })))
    assertEquals(
      CompileError.StripOutOfRange(1, inch(0, 1, 8), inch(36)),
      buildError(end, target, chevron(45, listOf(half, inch(0, 1, 16)))),
    )
    assertEquals(
      CompileError.NonPositiveWidth(0),
      buildError(end, target, chevron(45, listOf(Length.ZERO, half))),
    )
    run(build(end, target, chevron(45, List(8) { inch(0, 1, 8) })))
  }

  @Test
  fun chevronInEdgeGrainFails() {
    assertEquals(
      CompileError.PatternNotAllowedInGrain(GrainMode.EDGE_GRAIN),
      buildError(GrainMode.EDGE_GRAIN, Examples.e.finished, chevron(45)),
    )
  }

  @Test
  fun shortBoardsMillPanelOneToTheMinimumLength() {
    // Five rows of 1-3/4 + 1/8 and the 2" end trim make 11-3/8", under the 12" minimum.
    val r = build(end, dims(inch(6), inch(4)), chevron(30))
    assertEquals(5, r.recipe.crosscut("1").count)
    assertTrue(r.recipe.mill().parts.all { it.length == inch(12) })
    run(r)
  }
}
