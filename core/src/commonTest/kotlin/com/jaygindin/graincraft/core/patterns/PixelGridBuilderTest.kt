package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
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
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Part
import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.FlatteningTool
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.Nominal
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Worked example G, the painted checker that is example A, and the pixel grid's bounds. */
class PixelGridBuilderTest {
  private val end = GrainMode.END_GRAIN
  private val maple = "hard-maple"
  private val walnut = "black-walnut"
  private val cherry = "american-cherry"
  private val cell = inch(1, 1, 2)
  private val g: BuildResult
    get() = build(Examples.g.grainMode, Examples.g.finished, Examples.g.pattern)

  private val gPattern = Examples.g.pattern as PatternSpec.PixelGrid

  private fun grid(columns: Int, rows: Int, palette: List<String>, paint: (Int, Int) -> Int) =
    PatternSpec.PixelGrid(
      columns,
      rows,
      palette,
      List(columns * rows) { paint(it / columns, it % columns) },
    )

  /**
   * The species of the part under the middle of each cell, row by row, read from the finished
   * board, with the part's seed: what the board shows, whatever the recipe does to make it.
   */
  private fun RecipeRun.painted(columns: Int, rows: Int, s: Length): List<List<Part>> {
    val parts = boardParts()
    return List(rows) { r ->
      List(columns) { c ->
        val x = (s.nanometres * (2 * r + 1)) / 2.0
        val y = (s.nanometres * (2 * c + 1)) / 2.0
        parts.single { p ->
          val b = p.shape.bounds()
          x > b.x0 && x < b.x1 && y > b.y0 && y < b.y1
        }
      }
    }
  }

  private fun PatternSpec.PixelGrid.species(): List<List<String>> =
    cells.map { palette[it] }.chunked(columns)

  @Test
  fun exampleG_fitIsExact() {
    val r = g
    assertEquals(Examples.g.finished, r.actual)
    assertTrue(r.notes.isEmpty())
    assertEquals(View.END_GRAIN_FACE, r.recipe.view)
    assertEquals(List(3) { WoodRole("Wood ${it + 1}", RoleKind.MAIN) }, r.roles)
  }

  @Test
  fun exampleG_millsThreePanelsSplitAfterCellFour() {
    val recipe = g.recipe
    val parts = recipe.mill().parts
    // P1 is two maple boards, P2 the merged strips with its MM split in two, P3 two walnut boards.
    assertEquals(
      listOf(
        Triple(maple, 2, inch(6, 1, 8)) to listOf("1A", "1B"),
        Triple(maple, 2, inch(1, 5, 8)) to listOf("2A", "2B"),
        Triple(walnut, 1, inch(3)) to listOf("2A"),
        Triple(maple, 2, inch(1, 1, 2)) to listOf("2A", "2B"),
        Triple(cherry, 1, inch(3)) to listOf("2B"),
        Triple(walnut, 2, inch(6, 1, 8)) to listOf("3A", "3B"),
      ),
      parts.map { Triple(it.speciesId, it.count, it.width) to it.panelNames },
    )
    // H1 = s + 1/16; every panel is 4 or 2 slices of 1-3/4 plus 2", raised to the 12" minimum.
    assertTrue(parts.all { it.height == inch(1, 9, 16) && it.length == inch(12) })
    assertTrue(parts.all { it.count == it.strips.size && !it.laminated && it.bevel == null })
    assertEquals(
      listOf(inch(1, 5, 8), inch(3), inch(1, 1, 2)),
      recipe.panelStrips("2").take(3).map { it.width },
    )
    assertEquals(
      listOf(maple, walnut, maple, maple, cherry, maple),
      recipe.panelStrips("2").map { it.speciesId },
    )
    assertEquals(
      listOf(inch(1, 5, 8), inch(3), inch(1, 1, 2), inch(1, 1, 2), inch(3), inch(1, 5, 8)),
      recipe.panelStrips("2").map { it.width },
    )
    for ((panel, groups) in
      listOf(
        "1" to listOf(listOf(0), listOf(1)),
        "2" to listOf(listOf(0, 1, 2), listOf(3, 4, 5)),
      )) {
      assertEquals(
        Step.Split(panel, groups, listOf("${panel}A", "${panel}B")),
        recipe.stepsOf<Step.Split>().single { it.panel == panel },
      )
      assertEquals(ArrangeRule.PANEL, recipe.glue(panel).rule)
    }
    assertEquals(listOf("1", "2", "3"), recipe.stepsOf<Step.Glue>().dropLast(1).map { it.into })
    // Each strip has its own seed and its palette index as its wood role.
    val strips = parts.flatMap { it.strips }.sortedBy { it.id }
    assertEquals((0..9).toList(), strips.map { it.seedIndex })
    assertEquals(
      listOf(0, 0, 0, 1, 0, 0, 2, 0, 1, 1),
      strips.map { it.woodRole },
    )
  }

  @Test
  fun exampleG_flattensAndSlicesEachPanelForTheRowsThatUseIt() {
    val recipe = g.recipe
    val subPanels = listOf("1A", "1B", "2A", "2B", "3A", "3B")
    assertEquals(subPanels, recipe.stepsOf<Step.FlattenLongGrain>().map { it.panel })
    for (name in subPanels) {
      val flatten = recipe.flatten(name)
      assertEquals(cell, flatten.to)
      assertEquals(inch(0, 1, 16), flatten.allowance)
      assertEquals(FlatteningTool.PLANER, flatten.tool.tool)
    }
    assertEquals(
      subPanels.map { name ->
        val n = if (name.startsWith("3")) 2 else 4
        Step.Crosscut(name, n, inch(1, 5, 8), inch(0, 1, 8), List(n) { "$name/$it" }, cell)
      },
      recipe.stepsOf<Step.Crosscut>(),
    )
  }

  @Test
  fun exampleG_rowsTakeTheirPanelsSlicesInPaintedOrder() {
    val r = g
    val recipe = r.recipe
    assertEquals(ArrangeRule.PAINTED_ROWS, recipe.glue(recipe.board).rule)
    val rows = run(r).rows(r.actual.length)
    assertEquals(
      listOf(
        listOf("1A/0", "1B/0"),
        listOf("2A/0", "2B/0"),
        listOf("2B/1", "2A/1"),
        listOf("3A/0", "3B/0"),
        listOf("1A/1", "1B/1"),
        listOf("1A/2", "1B/2"),
        listOf("2A/2", "2B/2"),
        listOf("2B/3", "2A/3"),
        listOf("3A/1", "3B/1"),
        listOf("1A/3", "1B/3"),
      ),
      rows.map { it.assemblies },
    )
    val base = rows.first().placements.first()
    rows.forEachIndexed { i, row ->
      assertEquals(cell, row.height, "row $i")
      for (p in row.placements) {
        if (i == 2 || i == 7) {
          assertRotated180(relative(p, base), "row $i")
        } else {
          assertEquals(cell * i to Length.ZERO, assertTranslation(relative(p, base), "row $i"))
        }
      }
    }
    // The panels are 12-1/4" wide, so every row starts 1/8" outside the finished width.
    assertEquals(-inch(0, 1, 8).nanometres.toDouble(), base.transform.ty, 1e-6)
    assertEquals(
      Step.FlattenEndGrain(recipe.board, FlatteningMethod.ROUTER_SLED, inch(0, 1, 8)),
      recipe.stepsOf<Step.FlattenEndGrain>().single(),
    )
    val keep = Rect2(0.0, 0.0, inch(15).nanometres.toDouble(), inch(12).nanometres.toDouble())
    assertEquals(Step.Trim(recipe.board, keep, ends = false), recipe.steps.last())
  }

  @Test
  fun exampleG_boardShowsThePaintingAndStripsKeepTheirRings() {
    val r = g
    val painted = run(r).painted(8, 10, cell)
    assertEquals(gPattern.species(), painted.map { row -> row.map { it.strip.speciesId } })
    // A merged strip is one strip, so its cells share a seed in every row it makes, turned or not:
    // row 2's cherry and row 3's (row 2 turned) are the same cherry strip.
    val seeds = painted.map { row -> row.map { it.strip.seedIndex } }
    assertEquals(seeds[1][5], seeds[1][6])
    assertEquals(seeds[1][5], seeds[2][1])
    assertEquals(seeds[1][5], seeds[2][2])
    assertEquals(seeds[1].reversed(), seeds[2])
    // The split MM strip is two strips, one in each sub-panel.
    assertTrue(seeds[1][3] != seeds[1][4])
    assertEquals(seeds.take(5), seeds.drop(5))
  }

  @Test
  fun exampleG_cutPartsAndLumber() {
    val profile = ShopProfile()
    val parts = cutListOf(g.recipe, profile)
    for (part in parts) {
      assertEquals(Nominal.EIGHT_QUARTER, part.stock, "$part")
      assertEquals(inch(12), part.length, "$part")
    }
    // A 1-5/8" strip is cheaper planed to 1-5/8 and ripped 1-9/16; the others are ripped to width.
    assertEquals(
      listOf(
        inch(6, 1, 8),
        inch(1, 9, 16),
        inch(3),
        inch(1, 1, 2),
        inch(3),
        inch(6, 1, 8),
      ),
      parts.map { it.ripWidth },
    )
    val lumber = lumber(parts, profile)
    assertEquals(listOf(maple, walnut, cherry), lumber.bySpecies.map { it.speciesId })
    val (m, w, c) = lumber.bySpecies.map { it.boardFeet }
    val perInch = 2.0 * 12 / 144 * 1.3
    assertEquals(4.143750, m, 1e-6)
    assertEquals((2 * 6.25 + 1.6875 * 2 + 1.625 * 2) * perInch, m, 1e-9)
    assertEquals(3.385417, w, 1e-6)
    assertEquals(0.677083, c, 1e-6)
    assertEquals(
      listOf("4.1 BF", "3.4 BF", "0.7 BF", "8.2 BF"),
      listOf(m, w, c, lumber.total).map(::formatBoardFeet),
    )
  }

  @Test
  fun paintedCheckerEqualsExampleA() {
    val a = build(Examples.a.grainMode, Examples.a.finished, Examples.a.pattern)
    // 8 cells of 1-1/2 across 12", 12 rows along 18", walnut first like example A's wood A.
    val checker = grid(8, 12, listOf(walnut, maple)) { r, c -> (r + c) % 2 }
    val painted = build(end, Examples.a.finished, checker)
    assertEquals(a.actual, painted.actual)
    assertEquals(a.recipe.mill(), painted.recipe.mill())
    assertEquals(a.recipe.stepsOf<Step.Split>(), painted.recipe.stepsOf<Step.Split>())
    assertEquals(a.recipe.stepsOf<Step.Crosscut>(), painted.recipe.stepsOf<Step.Crosscut>())
    assertEquals(a.recipe.glue(a.recipe.board), painted.recipe.glue(painted.recipe.board))
    assertEquals(a.recipe, painted.recipe)
    assertEquals(
      checker.species(),
      run(painted).painted(8, 12, cell).map { row -> row.map { it.strip.speciesId } },
    )
  }

  @Test
  fun sameRowsEverywhereAreLaidTheSameWay() {
    val stripes = grid(4, 4, listOf(walnut, maple)) { _, c -> c / 2 }
    val r = build(end, dims(inch(8), inch(8)), stripes)
    assertEquals(ArrangeRule.SAME_WAY, r.recipe.glue(r.recipe.board).rule)
    assertEquals(
      stripes.species(),
      run(r).painted(4, 4, inch(2)).map { row -> row.map { it.strip.speciesId } },
    )
  }

  @Test
  fun lengthNoteWhenTheRowsDoNotReachTheTarget() {
    // 6 rows of 2" make 12", not the 14" target.
    val r = build(end, dims(inch(14), inch(8)), grid(4, 6, listOf(walnut)) { _, _ -> 0 })
    assertEquals(inch(12), r.actual.length)
    assertEquals(
      listOf(FitNote("""Length is 12" (target 14"), 2" under target, to keep squares square""")),
      r.notes,
    )
  }

  private fun manyPanels(distinct: Int) =
    audit(
      end,
      dims(inch(12), inch(12)),
      run(
        build(
          end,
          dims(inch(12), inch(12)),
          grid(12, 12, listOf(walnut, maple)) { r, c -> if (c <= r % distinct) 0 else 1 },
        ),
      ),
      Woods(emptyList()),
      Examples.fmt,
    )

  @Test
  fun manyPanelsInfo() {
    // Row r is walnut up to cell r: 12 rows, none the same as another or another reversed.
    val info = manyPanels(12).single { it.code == IssueCode.MANY_PANELS }
    assertEquals(Severity.INFO, info.severity)
    assertEquals("This grid needs 12 different panels.", info.title)
    assertTrue(manyPanels(11).any { it.code == IssueCode.MANY_PANELS })
    assertTrue(manyPanels(10).none { it.code == IssueCode.MANY_PANELS })
    val gIssues = audit(end, g.actual, run(g), Woods(emptyList()), Examples.fmt)
    assertTrue(gIssues.none { it.code == IssueCode.MANY_PANELS })
  }

  private val gTarget = Examples.g.finished

  @Test
  fun columnsRowsAndPaletteAreBounded() {
    val columns = CompileError.GridCountOutOfRange("columns", 1, 144)
    val rows = CompileError.GridCountOutOfRange("rows", 1, 144)
    val palette = CompileError.GridCountOutOfRange("palette", 1, 8)
    assertEquals(columns, buildError(end, gTarget, grid(0, 10, listOf(maple)) { _, _ -> 0 }))
    assertEquals(columns, buildError(end, gTarget, grid(145, 1, listOf(maple)) { _, _ -> 0 }))
    assertEquals(rows, buildError(end, gTarget, grid(8, 0, listOf(maple)) { _, _ -> 0 }))
    assertEquals(rows, buildError(end, gTarget, grid(8, 145, listOf(maple)) { _, _ -> 0 }))
    assertEquals(palette, buildError(end, gTarget, grid(8, 10, emptyList()) { _, _ -> 0 }))
    val nine = List(9) { "w$it" }
    assertEquals(palette, buildError(end, gTarget, grid(8, 10, nine) { _, _ -> 0 }))
    run(build(end, gTarget, grid(8, 10, nine.take(8)) { _, c -> c }))
    // 144 columns pass the count, but 144 cells across 24" are 1/6" each.
    assertEquals(
      CompileError.CellTooSmall(inch(0, 1, 4)),
      buildError(end, dims(inch(36), inch(24)), grid(144, 144, listOf(maple)) { _, _ -> 0 }),
    )
  }

  @Test
  fun cellIsAtLeastAQuarterInch() {
    val target = dims(inch(12), inch(12))
    assertEquals(
      CompileError.CellTooSmall(inch(0, 1, 4)),
      buildError(end, target, grid(49, 48, listOf(maple, walnut)) { _, c -> c % 2 }),
    )
    run(build(end, target, grid(48, 48, listOf(maple, walnut)) { _, c -> c % 2 }))
  }

  @Test
  fun rowsMustMakeABoardSixToThirtySixInchesLong() {
    val target = dims(inch(18), inch(12))
    val length = CompileError.OutOfRange("gridLength", inch(6), inch(36))
    // 144 rows of 1-1/2" would make a 216" board.
    assertEquals(length, buildError(end, target, grid(8, 144, listOf(maple)) { _, _ -> 0 }))
    assertEquals(length, buildError(end, target, grid(8, 25, listOf(maple)) { _, _ -> 0 }))
    assertEquals(length, buildError(end, target, grid(8, 3, listOf(maple)) { _, _ -> 0 }))
    assertEquals(
      inch(36),
      build(end, target, grid(8, 24, listOf(maple)) { _, _ -> 0 }).actual.length,
    )
    assertEquals(inch(6), build(end, target, grid(8, 4, listOf(maple)) { _, _ -> 0 }).actual.length)
  }

  @Test
  fun cellsMatchTheGridAndThePalette() {
    assertEquals(
      CompileError.GridCellCount(80, 79),
      buildError(end, gTarget, gPattern.copy(cells = gPattern.cells.drop(1))),
    )
    assertEquals(
      CompileError.GridCellCount(80, 81),
      buildError(end, gTarget, gPattern.copy(cells = gPattern.cells + 0)),
    )
    val bad = gPattern.cells.toMutableList()
    bad[17] = 3
    assertEquals(
      CompileError.PaintOutOfPalette(17),
      buildError(end, gTarget, gPattern.copy(cells = bad)),
    )
    bad[17] = -1
    assertEquals(
      CompileError.PaintOutOfPalette(17),
      buildError(end, gTarget, gPattern.copy(cells = bad)),
    )
  }

  @Test
  fun pixelGridInEdgeGrainFails() {
    assertEquals(
      CompileError.PatternNotAllowedInGrain(GrainMode.EDGE_GRAIN),
      buildError(GrainMode.EDGE_GRAIN, gTarget, gPattern),
    )
  }

  @Test
  fun deepCellOverCutDepthFails() {
    // 4 cells across 12" are 3" deep, past a 2-1/2" cut; the 12-1/4" panel is split first.
    assertEquals(
      BuildOutcome.Failed(
        CompileError.CutTooDeep("crosscutting panel 1A into slices", inch(3), inch(2, 1, 2)),
      ),
      outcome(
        end,
        dims(inch(12), inch(12)),
        grid(4, 4, listOf(maple, walnut)) { r, c -> (r + c) % 2 },
        ShopProfile(maxCutDepth = inch(2, 1, 2)),
      ),
    )
  }

  @Test
  fun aRowUsedOnceInAnOddPlaceIsStillPainted() {
    // Palindromic and lopsided rows, a turned row before its unturned twin, and a lone cell.
    val pattern =
      grid(5, 6, listOf(walnut, maple, cherry)) { r, c ->
        when (r) {
          0 -> listOf(0, 0, 1, 2, 2)[c]
          1 -> listOf(2, 2, 1, 0, 0)[c]
          2 -> listOf(1, 0, 2, 0, 1)[c]
          3 -> listOf(0, 0, 1, 2, 2)[c]
          4 -> 1
          else -> if (c == 4) 2 else 0
        }
      }
    val r = build(end, dims(inch(12), inch(10)), pattern)
    assertEquals(ArrangeRule.PAINTED_ROWS, r.recipe.glue(r.recipe.board).rule)
    assertEquals(4, r.recipe.stepsOf<Step.Glue>().count { it.rule == ArrangeRule.PANEL })
    assertEquals(
      pattern.species(),
      run(r).painted(5, 6, inch(2)).map { row -> row.map { it.strip.speciesId } },
    )
  }
}
