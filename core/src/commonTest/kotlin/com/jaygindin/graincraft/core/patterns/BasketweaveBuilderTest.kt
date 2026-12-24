package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.audit.Issue
import com.jaygindin.graincraft.core.audit.IssueCode
import com.jaygindin.graincraft.core.audit.Severity
import com.jaygindin.graincraft.core.audit.audit
import com.jaygindin.graincraft.core.design.FlatteningMethod
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.fabrication.cutListOf
import com.jaygindin.graincraft.core.fabrication.formatBoardFeet
import com.jaygindin.graincraft.core.fabrication.lumber
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.layout.layoutOf
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Assembly
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.FlatteningTool
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.Nominal
import com.jaygindin.graincraft.core.units.sum
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Worked example F and the basketweave builder's bounds. */
class BasketweaveBuilderTest {
  private val end = GrainMode.END_GRAIN
  private val walnut = "black-walnut"
  private val maple = "hard-maple"
  private val half = inch(0, 1, 2)
  private val wide = inch(0, 9, 16)
  private val cell = inch(1, 1, 2)
  private val identity = listOf(1.0, 0.0, 0.0, 1.0)
  private val quarterTurn = listOf(0.0, -1.0, 1.0, 0.0)

  private val f: BuildResult
    get() = build(Examples.f.grainMode, Examples.f.finished, Examples.f.pattern)

  private fun weave(cell: Length, strips: List<String> = listOf("a", "b", "a")) =
    PatternSpec.Basketweave(strips, cell)

  private fun len(x: Double) = Length(x.roundToLong())

  private fun nm(l: Length) = l.nanometres.toDouble()

  /** The assembly's box, as (x0, y0, x1, y1). */
  private fun Assembly.box(): List<Length> {
    val b = parts.map { it.shape.bounds() }
    return listOf(b.minOf { it.x0 }, b.minOf { it.y0 }, b.maxOf { it.x1 }, b.maxOf { it.y1 })
      .map(::len)
  }

  /** One sub-panel of example F, left to right: 5 cells, the inner strips milled 1/16 wider. */
  private val subPanelWidths =
    listOf(half, half, wide) +
      List(3) { listOf(wide, half, wide) }.flatten() +
      listOf(wide, half, half)

  @Test
  fun exampleF_fit() {
    val r = f
    val recipe = r.recipe
    assertEquals(Examples.f.finished, r.actual)
    assertTrue(r.notes.isEmpty())
    assertEquals(View.END_GRAIN_FACE, recipe.view)
    // N = 10 rows of slices t = 1-5/8 thick, each a cell c = 1-1/2 along the board, cut from
    // each of panel 2's two sub-panels.
    for (name in listOf("2A", "2B")) {
      assertEquals(
        Step.Crosscut(name, 10, inch(1, 5, 8), inch(0, 1, 8), List(10) { "$name/$it" }, cell),
        recipe.crosscut(name),
      )
    }
    assertEquals(2, recipe.stepsOf<Step.Crosscut>().size)
    // m = ceil(13.75 / 1.5) = 10 sticks.
    assertEquals(10, recipe.glue("2").placements.size)
    // w = c / 3 = 1/2, the width of every maple strip.
    val strips = recipe.panelStrips("1")
    assertTrue(strips.filter { it.speciesId == maple }.all { it.width == half })
    // L1 = 10 × (1-5/8 + 1/8) + 2 = 19-1/2.
    assertTrue(recipe.mill().parts.all { it.length == inch(19, 1, 2) })
  }

  @Test
  fun exampleF_panelOneIsTwoSubPanelsOfFiveCells() {
    val recipe = f.recipe
    val parts = recipe.mill().parts
    assertEquals(
      listOf(Triple(walnut, 4, half), Triple(maple, 10, half), Triple(walnut, 16, wide)),
      parts.map { Triple(it.speciesId, it.count, it.width) },
    )
    // H1 = c + 1/16.
    assertTrue(parts.all { it.height == inch(1, 9, 16) && it.panelNames == listOf("1A", "1B") })
    assertTrue(parts.all { it.count == it.strips.size && !it.laminated && it.bevel == null })
    assertEquals(inch(8), subPanelWidths.sum())
    val strips = recipe.panelStrips("1")
    assertEquals(subPanelWidths + subPanelWidths, strips.map { it.width })
    assertEquals(List(30) { if (it % 3 == 1) maple else walnut }, strips.map { it.speciesId })
    assertEquals((0..29).toList(), strips.map { it.seedIndex })
    assertEquals(List(30) { if (it % 3 == 1) 1 else 0 }, strips.map { it.woodRole })
    assertEquals(ArrangeRule.PANEL, recipe.glue("1").rule)
    assertEquals(
      Step.Split("1", listOf((0..14).toList(), (15..29).toList()), listOf("1A", "1B")),
      recipe.stepsOf<Step.Split>().single { it.panel == "1" },
    )
    for (name in listOf("1A", "1B")) {
      val flatten = recipe.flatten(name)
      assertEquals(cell, flatten.to)
      assertEquals(inch(0, 1, 16), flatten.allowance)
      assertEquals(FlatteningTool.PLANER, flatten.tool.tool)
    }
  }

  @Test
  fun exampleF_ripsEachSubPanelIntoFiveSticks() {
    val recipe = f.recipe
    val rips = recipe.stepsOf<Step.RipAssembly>()
    assertEquals(listOf("1A", "1B"), rips.map { it.from })
    val assemblies = run(f).assemblies
    // Sub-panels keep panel 1's coordinates, so 1B starts 8" across.
    for ((rip, start) in rips.zip(listOf(Length.ZERO, inch(8)))) {
      assertEquals(inch(0, 1, 8), rip.kerf)
      assertEquals(cell, rip.depth)
      assertEquals(List(5) { "${rip.from}/$it" }, rip.names)
      // Each cut runs down the middle of the 1/8" between cells: at 1-9/16, 3-3/16, ….
      assertEquals(
        (1..4).map { start + inch(1, 5, 8) * it - inch(0, 1, 16) },
        rip.lines.map { len(it.point.x) },
      )
      assertTrue(rip.lines.all { it.direction.x == 0.0 })
      rip.names.forEachIndexed { i, name ->
        val stick = assemblies.getValue(name)
        val x0 = start + inch(1, 5, 8) * i
        assertEquals(listOf(x0, Length.ZERO, x0 + cell, cell), stick.box(), name)
        // The kerf takes the extra 1/16 off each wide strip, so the stick is one whole cell.
        assertEquals(
          List(3) { half },
          stick.parts.map { len(it.shape.bounds().let { b -> b.x1 - b.x0 }) },
        )
        assertEquals(inch(19, 1, 2), stick.length)
      }
    }
  }

  @Test
  fun exampleF_panelTwoTurnsEveryOtherStickAndIsNotFlattened() {
    val recipe = f.recipe
    val glue = recipe.glue("2")
    assertEquals(ArrangeRule.STICKS_ALTERNATE_TURNED, glue.rule)
    assertEquals(
      List(5) { "1A/$it" } + List(5) { "1B/$it" },
      glue.placements.map { it.assembly },
    )
    glue.placements.forEachIndexed { i, p ->
      val t = p.transform
      assertEquals(if (i % 2 == 1) quarterTurn else identity, listOf(t.a, t.b, t.c, t.d), "$i")
    }
    assertTrue(recipe.stepsOf<Step.FlattenLongGrain>().none { it.panel.startsWith("2") })
    // 15" is over the 12" crosscut, so panel 2 is glued as 2A from 1A's sticks and 2B from 1B's.
    assertEquals(
      Step.Split("2", listOf((0..14).toList(), (15..29).toList()), listOf("2A", "2B")),
      recipe.stepsOf<Step.Split>().single { it.panel == "2" },
    )
    val assemblies = run(f).assemblies
    assertEquals(
      listOf(Length.ZERO, Length.ZERO, inch(7, 1, 2), cell),
      assemblies.getValue("2A").box(),
    )
    assertEquals(
      listOf(inch(7, 1, 2), Length.ZERO, inch(15), cell),
      assemblies.getValue("2B").box(),
    )
    val panel = assemblies.getValue("2")
    assertEquals(listOf(Length.ZERO, Length.ZERO, inch(15), cell), panel.box())
    assertEquals(inch(19, 1, 2), panel.length)
    // Every cell sits a cell wide across panel 2, its strips upright or turned flat.
    val cells = panel.parts.groupBy { (it.shape.bounds().x0 / nm(cell)).toInt() }
    assertEquals((0..9).toList(), cells.keys.sorted())
    for ((i, parts) in cells) {
      val widths = parts.map { len(it.shape.bounds().let { b -> b.x1 - b.x0 }) }
      val heights = parts.map { len(it.shape.bounds().let { b -> b.y1 - b.y0 }) }
      if (i % 2 == 1) {
        assertEquals(List(3) { cell } to List(3) { half }, widths to heights, "cell $i")
      } else {
        assertEquals(List(3) { half } to List(3) { cell }, widths to heights, "cell $i")
      }
    }
  }

  @Test
  fun exampleF_rowsShiftByOneCell() {
    val r = f
    val recipe = r.recipe
    assertEquals(ArrangeRule.ROWS_SHIFTED_BY_CELL, recipe.glue(recipe.board).rule)
    val rows = run(r).rows(r.actual.length)
    assertEquals(10, rows.size)
    val base = rows.first().placements.first()
    rows.forEachIndexed { i, row ->
      assertEquals(cell, row.height, "row $i")
      assertEquals(listOf("2A/$i", "2B/$i"), row.assemblies)
      // Both slices of a row share one transform, so a shifted row moves as a whole.
      for (p in row.placements) {
        val (dx, dy) = assertTranslation(relative(p, base), "row $i")
        assertEquals(cell * i, dx, "row $i")
        assertEquals(if (i % 2 == 1) cell else Length.ZERO, dy, "row $i")
      }
    }
    // Both kinds of row cover the 12-1/4" before trimming: the unshifted rows from -2-1/4.
    assertEquals(len(-nm(inch(2, 1, 4))), len(base.transform.ty))
    assertEquals(
      Step.FlattenEndGrain(recipe.board, FlatteningMethod.ROUTER_SLED, inch(0, 1, 8)),
      recipe.stepsOf<Step.FlattenEndGrain>().single(),
    )
    assertEquals(
      Step.Trim(recipe.board, Rect2(0.0, 0.0, nm(inch(15)), nm(inch(12))), ends = false),
      recipe.steps.last(),
    )
  }

  @Test
  fun exampleF_cutPartsAndLumber() {
    val profile = ShopProfile()
    val parts = cutListOf(f.recipe, profile)
    assertEquals(
      listOf(Triple(walnut, 4, half), Triple(maple, 10, half), Triple(walnut, 16, wide)),
      parts.map { Triple(it.speciesId, it.count, it.ripWidth) },
    )
    for (part in parts) {
      assertEquals(Nominal.EIGHT_QUARTER, part.stock, "$part")
      assertEquals(inch(1, 9, 16), part.fromThickness, "$part")
      assertEquals(inch(19, 1, 2), part.length, "$part")
    }
    val lumber = lumber(parts, profile)
    assertEquals(listOf(walnut, maple), lumber.bySpecies.map { it.speciesId })
    val (w, m) = lumber.bySpecies.map { it.boardFeet }
    assertEquals(4.753125, w, 1e-9)
    assertEquals(12.5 * 19.5 / 144 * 1.3, m, 1e-9)
    assertEquals(
      listOf("4.8 BF", "2.2 BF", "7.0 BF"),
      listOf(w, m, lumber.total).map(::formatBoardFeet),
    )
  }

  @Test
  fun exampleF_warnsToLetPanelOneCure() {
    val r = f
    val issues = audit(end, r.actual, run(r), Woods(emptyList()), Examples.fmt)
    val cure = issues.single { it.code == IssueCode.TWO_GENERATION_CURE }
    assertEquals(Severity.INFO, cure.severity)
    assertEquals("Let the first glue-up cure fully before ripping it.", cure.title)
  }

  @Test
  fun oneGenerationBoardsHaveNoCureNote() {
    val a = build(Examples.a.grainMode, Examples.a.finished, Examples.a.pattern)
    val issues: List<Issue> = audit(end, a.actual, run(a), Woods(emptyList()), Examples.fmt)
    assertTrue(issues.none { it.code == IssueCode.TWO_GENERATION_CURE })
  }

  @Test
  fun rolesAreEachWoodWithTheMiddleOfThreeAsContrast() {
    assertEquals(
      listOf(WoodRole("Wood 1", RoleKind.MAIN), WoodRole("Wood 2", RoleKind.CONTRAST)),
      f.roles,
    )
    val target = dims(inch(15), inch(12))
    assertEquals(
      listOf(RoleKind.MAIN, RoleKind.CONTRAST, RoleKind.MAIN),
      build(end, target, weave(cell, listOf("a", "b", "c"))).roles.map { it.kind },
    )
    assertEquals(
      listOf(WoodRole("Wood 1", RoleKind.MAIN), WoodRole("Wood 2", RoleKind.MAIN)),
      build(end, target, weave(cell, listOf("a", "b", "a", "b"))).roles,
    )
  }

  @Test
  fun layoutTiles() {
    val r = f
    val layout = layoutOf(run(r), r.actual)
    val l = r.actual.length.nanometres
    val w = r.actual.width.nanometres
    var area = 0L
    for (p in layout.pieces) {
      assertEquals(4, p.polygon.size, "pieces are rectangles: $p")
      val x0 = p.polygon.minOf { it.x.nanometres }
      val x1 = p.polygon.maxOf { it.x.nanometres }
      val y0 = p.polygon.minOf { it.y.nanometres }
      val y1 = p.polygon.maxOf { it.y.nanometres }
      assertTrue(x0 >= 0 && x1 <= l && y0 >= 0 && y1 <= w && x1 > x0 && y1 > y0, "$p")
      area += (x1 - x0) * (y1 - y0)
    }
    assertEquals(l * w, area)
    // Rectangles inside the board whose areas sum to the board's tile it when none overlap.
    val boxes =
      layout.pieces.map { p ->
        listOf(
          p.polygon.minOf { it.x },
          p.polygon.minOf { it.y },
          p.polygon.maxOf { it.x },
          p.polygon.maxOf { it.y },
        )
      }
    for (i in boxes.indices) {
      for (j in i + 1 until boxes.size) {
        val (a, b) = boxes[i] to boxes[j]
        val overlap = a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]
        assertTrue(!overlap, "pieces overlap: ${layout.pieces[i]} and ${layout.pieces[j]}")
      }
    }
  }

  @Test
  fun turnedCellsShowTurnedTransform() {
    val r = f
    val layout = layoutOf(run(r), r.actual)
    for (row in listOf(Length.ZERO, cell)) {
      val pieces = layout.pieces.filter { p -> p.polygon.minOf { it.x } == row }
      // A strip's seed is its place in panel 1, three strips to a cell, one cell to a stick.
      val byStick = pieces.groupBy { it.seedIndex / 3 }
      assertTrue(byStick.keys.any { it % 2 == 0 } && byStick.keys.any { it % 2 == 1 })
      val upright = byStick.entries.first { it.key % 2 == 0 }.value.first().transform
      val quarterTurns = setOf(quarterTurn, listOf(0.0, 1.0, -1.0, 0.0))
      for ((stick, cellPieces) in byStick) {
        for (p in cellPieces) {
          val t = p.transform * upright.inverse()
          val linear = listOf(t.a, t.b, t.c, t.d)
          if (stick % 2 == 0) assertEquals(identity, linear, "stick $stick")
          else assertTrue(linear in quarterTurns, "stick $stick: $linear")
        }
      }
    }
  }

  private val cellRange = CompileError.OutOfRange("targetCell", inch(0, 3, 4), inch(3))

  @Test
  fun cellIsThreeQuartersToThreeInches() {
    val target = dims(inch(15), inch(12))
    assertEquals(cellRange, buildError(end, target, weave(inch(0, 11, 16))))
    assertEquals(cellRange, buildError(end, target, weave(inch(3, 1, 16))))
    run(build(end, target, weave(inch(0, 3, 4))))
    run(build(end, target, weave(inch(3))))
  }

  @Test
  fun nonPositiveCellFails() {
    assertEquals(
      CompileError.NonPositiveDimension("targetCell"),
      buildError(end, dims(inch(15), inch(12)), weave(Length.ZERO)),
    )
  }

  @Test
  fun cellHoldsTwoToFiveStrips() {
    val target = dims(inch(15), inch(12))
    val count = CompileError.CellStripCount(2, 5)
    assertEquals(count, buildError(end, target, weave(cell, emptyList())))
    assertEquals(count, buildError(end, target, weave(cell, listOf("a"))))
    assertEquals(count, buildError(end, target, weave(cell, List(6) { "s$it" })))
    run(build(end, target, weave(cell, listOf("a", "b"))))
    run(build(end, target, weave(cell, List(5) { "s$it" })))
  }

  @Test
  fun everyStripIsAtLeastAnEighth() {
    // 6-3/8" is 8-1/2 cells of 3/4", which rounds up to 9 cells, the smallest a cell can shrink to.
    val r = build(end, dims(inch(6, 3, 8), inch(6)), weave(inch(0, 3, 4), List(5) { "s$it" }))
    val c = inch(6, 3, 8) / 9
    assertEquals(c, r.recipe.flatten("1").to)
    val narrowest = r.recipe.panelStrips("1").minOf { it.width }
    assertEquals(c / 5, narrowest)
    assertTrue(narrowest >= inch(0, 1, 8), "$narrowest")
    run(r)
  }

  @Test
  fun basketweaveInEdgeGrainFails() {
    assertEquals(
      CompileError.PatternNotAllowedInGrain(GrainMode.EDGE_GRAIN),
      buildError(GrainMode.EDGE_GRAIN, dims(inch(15), inch(12)), weave(cell)),
    )
  }

  @Test
  fun cellOverCutDepthFails() {
    // A 3" cell rips 3" deep sticks from panel 1, deeper than a 2-1/2" cut.
    assertEquals(
      BuildOutcome.Failed(
        CompileError.CutTooDeep("ripping panel 1A into pieces", inch(3), inch(2, 1, 2)),
      ),
      outcome(
        end,
        dims(inch(15), inch(12)),
        weave(inch(3)),
        ShopProfile(maxCutDepth = inch(2, 1, 2)),
      ),
    )
  }

  @Test
  fun shortBoardsMillPanelOneToTheMinimumLength() {
    // 4 rows of 1-3/4 and the 2" end trim make 9", under the 12" minimum.
    val r = build(end, dims(inch(6), inch(6)), weave(cell))
    assertTrue(r.recipe.mill().parts.all { it.length == inch(12) })
    run(r)
  }

  @Test
  fun oneCellSubPanelsAreSticksWithoutARip() {
    // A 2" planer takes one cell at a time, so each cell is its own sub-panel and its own stick.
    val profile = ShopProfile(planerMaxWidth = inch(2))
    val r = build(end, Examples.f.finished, Examples.f.pattern, profile)
    val names = List(10) { "1" + ('A' + it) }
    assertTrue(r.recipe.stepsOf<Step.RipAssembly>().isEmpty())
    assertEquals(names, r.recipe.glue("2").placements.map { it.assembly })
    assertTrue(r.recipe.mill().parts.all { it.width == half })
    assertEquals(
      listOf(Length.ZERO, Length.ZERO, inch(15), cell),
      run(r).assemblies.getValue("2").box(),
    )
  }

  @Test
  fun panelOneIsSplitOnlyForThePlaner() {
    // 8 cells make panel 1 12-7/8" wide: over the 12" crosscut, but panel 1 is ripped, not
    // crosscut, and it fits the 13" planer whole.
    val r = build(end, dims(inch(15), inch(10)), Examples.f.pattern)
    assertEquals(8, r.recipe.glue("2").placements.size)
    assertTrue(r.recipe.stepsOf<Step.Split>().isEmpty())
    assertEquals(inch(12, 7, 8), r.recipe.panelStrips("1").map { it.width }.sum())
    assertEquals(cell, r.recipe.flatten("1").to)
    run(r)
  }

  @Test
  fun panelTwoNeverExceedsTheCrosscut() {
    val cases =
      listOf(
        Triple(Examples.f.finished, cell, ShopProfile()),
        Triple(dims(inch(36), inch(24)), inch(0, 3, 4), ShopProfile()),
        Triple(dims(inch(20), inch(16)), inch(3), ShopProfile()),
        Triple(Examples.f.finished, cell, ShopProfile(crosscutMaxWidth = inch(5))),
        Triple(dims(inch(18), inch(11)), inch(1, 3, 4), ShopProfile(crosscutMaxWidth = inch(8))),
      )
    for ((target, c, profile) in cases) {
      val r = build(end, target, weave(c), profile)
      val assemblies = run(r).assemblies
      val cuts = r.recipe.stepsOf<Step.Crosscut>()
      assertTrue(cuts.isNotEmpty())
      for (cut in cuts) {
        val box = assemblies.getValue(cut.from).box()
        val width = box[2] - box[0]
        assertTrue(width <= profile.crosscutMaxWidth, "$target $c: ${cut.from} is $width")
      }
    }
  }

  @Test
  fun crosscutNarrowerThanACellFails() {
    val profile = ShopProfile(crosscutMaxWidth = inch(1))
    assertEquals(
      BuildOutcome.Failed(CompileError.NoValidSplit("2", inch(1))),
      outcome(end, Examples.f.finished, Examples.f.pattern, profile),
    )
  }

  @Test
  fun planerNarrowerThanACellFails() {
    val profile = ShopProfile(planerMaxWidth = inch(1))
    assertEquals(
      BuildOutcome.Failed(CompileError.NoValidSplit("1", inch(1))),
      outcome(end, Examples.f.finished, Examples.f.pattern, profile),
    )
  }
}
