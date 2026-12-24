package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.design.FlatteningMethod
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.FlatteningTool
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.sum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CheckerboardBuilderTest {
  private val end = GrainMode.END_GRAIN

  private fun checker(cell: Length) = PatternSpec.Checkerboard("a", "b", cell)

  private fun nm(l: Length) = l.nanometres.toDouble()

  private val a: BuildResult
    get() = build(Examples.a.grainMode, Examples.a.finished, Examples.a.pattern)

  @Test
  fun checkerCellOverCutDepthFails() {
    // A 3-1/2" cell makes 3-1/2" rows, deeper than the default 3" cut.
    assertEquals(
      BuildOutcome.Failed(
        CompileError.CutTooDeep("crosscutting panel 1 into slices", inch(3, 1, 2), inch(3)),
      ),
      outcome(end, dims(inch(14), inch(7)), checker(inch(3, 1, 2))),
    )
  }

  @Test
  fun exampleA_milledParts() {
    val recipe = a.recipe
    val parts = recipe.mill().parts
    assertEquals(
      listOf(
        Triple("black-walnut", 1, inch(1, 5, 8)),
        Triple("hard-maple", 3, inch(1, 1, 2)),
        Triple("black-walnut", 3, inch(1, 1, 2)),
        Triple("hard-maple", 1, inch(1, 5, 8)),
      ),
      parts.map { Triple(it.speciesId, it.count, it.width) },
    )
    assertTrue(parts.all { it.height == inch(1, 9, 16) && it.length == inch(23) })
    assertEquals(
      listOf(listOf("1A"), listOf("1A", "1B"), listOf("1A", "1B"), listOf("1B")),
      parts.map { it.panelNames },
    )
    assertTrue(parts.all { it.count == it.strips.size && !it.laminated && it.bevel == null })
  }

  @Test
  fun exampleA_panelOne() {
    val recipe = a.recipe
    val strips = recipe.panelStrips("1")
    assertEquals(
      listOf(inch(1, 5, 8)) + List(6) { inch(1, 1, 2) } + listOf(inch(1, 5, 8)),
      strips.map { it.width },
    )
    assertEquals(
      List(8) { if (it % 2 == 0) "black-walnut" else "hard-maple" },
      strips.map { it.speciesId },
    )
    assertEquals((0..7).toList(), strips.map { it.seedIndex })
    assertEquals(List(8) { it % 2 }, strips.map { it.woodRole })
    assertEquals(ArrangeRule.PANEL, recipe.glue("1").rule)
    assertEquals(
      Step.Split("1", listOf((0..3).toList(), (4..7).toList()), listOf("1A", "1B")),
      recipe.stepsOf<Step.Split>().single(),
    )
    for (name in listOf("1A", "1B")) {
      val flatten = recipe.flatten(name)
      assertEquals(inch(1, 1, 2), flatten.to)
      assertEquals(inch(0, 1, 16), flatten.allowance)
      assertEquals(FlatteningTool.PLANER, flatten.tool.tool)
      assertEquals(
        Step.Crosscut(
          name,
          12,
          inch(1, 5, 8),
          inch(0, 1, 8),
          List(12) { "$name/$it" },
          inch(1, 1, 2),
        ),
        recipe.crosscut(name),
      )
    }
  }

  @Test
  fun exampleA_rowsAlternateRotated() {
    val r = a
    val recipe = r.recipe
    assertEquals(View.END_GRAIN_FACE, recipe.view)
    assertEquals(ArrangeRule.ALTERNATE_ROTATED, recipe.glue(recipe.board).rule)
    val rows = run(r).rows(r.actual.length)
    assertEquals(12, rows.size)
    val base = rows.first().placements.first()
    rows.forEachIndexed { i, row ->
      assertEquals(inch(1, 1, 2), row.height, "row $i")
      val odd = i % 2 == 1
      assertEquals(if (odd) listOf("1B/$i", "1A/$i") else listOf("1A/$i", "1B/$i"), row.assemblies)
      for (p in row.placements) {
        val t = relative(p, base)
        if (odd) assertRotated180(t, "row $i") else assertTranslation(t, "row $i")
      }
    }
    assertEquals(
      Step.FlattenEndGrain(recipe.board, FlatteningMethod.ROUTER_SLED, inch(0, 1, 8)),
      recipe.stepsOf<Step.FlattenEndGrain>().single(),
    )
    assertEquals(
      Step.Trim(recipe.board, Rect2(0.0, 0.0, nm(inch(18)), nm(inch(12))), ends = false),
      recipe.steps.last(),
    )
    assertEquals(Examples.a.finished, r.actual)
    assertTrue(r.notes.isEmpty())
  }

  @Test
  fun exampleA_faceAndSeeds() {
    val run = run(a)
    val columns = run.faceColumns()
    assertEquals(List(8) { inch(1, 1, 2) }, columns.map { it.second })
    val parts = run.boardParts()
    fun seeds(slice: Int) =
      parts
        .filter { it.sliceIndex == slice }
        .sortedBy { it.shape.bounds().y0 }
        .map { it.strip.seedIndex }
    assertEquals((0..7).toList(), seeds(0))
    assertEquals((7 downTo 0).toList(), seeds(1))
    assertEquals(96, parts.size)
  }

  @Test
  fun rolesAreTwoContrastingWoods() {
    assertEquals(
      listOf(WoodRole("Wood A", RoleKind.CONTRAST), WoodRole("Wood B", RoleKind.CONTRAST)),
      a.roles,
    )
  }

  @Test
  fun checkerboardRoundsToEvenColumns() {
    val r = build(end, dims(inch(18), inch(12)), checker(inch(1, 3, 4)))
    assertEquals(List(6) { inch(2) }, run(r).faceColumns().map { it.second })
    assertEquals(9, run(r).rows(r.actual.length).size)
    assertEquals(inch(18), r.actual.length)
  }

  @Test
  fun checkerboardReportsActualLength() {
    val r = build(end, dims(inch(17), inch(12)), checker(inch(1, 1, 2)))
    assertEquals(8, run(r).faceColumns().size)
    assertEquals(11, run(r).rows(r.actual.length).size)
    assertEquals(inch(16, 1, 2), r.actual.length)
    assertEquals(
      listOf(
        FitNote("""Length is 16-1/2" (target 17"), 1/2" under target, to keep squares square"""),
      ),
      r.notes,
    )
    val trim = r.recipe.stepsOf<Step.Trim>().single()
    assertEquals(nm(inch(16, 1, 2)), trim.keep.x1)
  }

  @Test
  fun checkerboardOverTargetSaysOver() {
    // 12" wide with 1-1/2" cells: 8 columns, and 16-3/4" rounds to 11 rows, 16-1/2" long.
    val r = build(end, dims(inch(16, 1, 4), inch(12)), checker(inch(1, 1, 2)))
    assertEquals(inch(16, 1, 2), r.actual.length)
    assertEquals(
      listOf(
        FitNote("""Length is 16-1/2" (target 16-1/4"), 1/4" over target, to keep squares square"""),
      ),
      r.notes,
    )
  }

  @Test
  fun checkerboardCellLargerThanBoardClampsToTwoColumns() {
    // The 6" rows are deeper than the default cut, so the shop saw is taken to be a deep one.
    val deep = ShopProfile(maxCutDepth = inch(8))
    val r = build(end, dims(inch(18), inch(12)), checker(inch(20)), deep)
    assertEquals(listOf(inch(6), inch(6)), run(r).faceColumns().map { it.second })
  }

  @Test
  fun checkerboardColumnsSumToWidthExactly() {
    val r = build(end, dims(inch(10), inch(10)), checker(inch(1, 3, 4)))
    val widths = run(r).faceColumns().map { it.second }
    assertEquals(6, widths.size)
    assertEquals(inch(10), widths.sum())
    assertEquals(inch(10), r.actual.width)
    val rows = run(r).rows(r.actual.length)
    assertEquals(rows.last().start + rows.last().height, r.actual.length)
    assertTrue(rows.dropLast(1).all { it.height == inch(10) / 6 })
  }

  @Test
  fun checkerboardInEdgeGrainFails() {
    assertEquals(
      CompileError.PatternNotAllowedInGrain(GrainMode.EDGE_GRAIN),
      buildError(GrainMode.EDGE_GRAIN, dims(inch(16), inch(8)), checker(inch(1))),
    )
  }

  private val elementRange = inch(0, 1, 4)..inch(36)

  @Test
  fun nonPositiveCellFails() {
    assertEquals(
      CompileError.NonPositiveDimension("targetCell"),
      buildError(end, dims(inch(16), inch(12)), checker(Length.ZERO)),
    )
  }

  @Test
  fun oneMillimetreCellFailsWithoutBuildingTheBoard() {
    assertEquals(
      CompileError.OutOfRange("targetCell", elementRange.start, elementRange.endInclusive),
      buildError(end, dims(inch(18), inch(12)), checker(Length.millimetres(1.0))),
    )
  }

  @Test
  fun sixtyFourthInchCellFails() {
    assertTrue(
      buildError(end, dims(inch(36), inch(24)), checker(inch(0, 1, 64))) is CompileError.OutOfRange,
    )
  }

  @Test
  fun quarterInchCellIsAllowed() {
    run(build(end, dims(inch(18), inch(12)), checker(inch(0, 1, 4))))
  }

  @Test
  fun cellOverThirtySixInchesFails() {
    assertEquals(
      CompileError.OutOfRange("targetCell", elementRange.start, elementRange.endInclusive),
      buildError(end, dims(inch(18), inch(12)), checker(inch(37))),
    )
  }
}
