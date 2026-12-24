package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BrickBuilderTest {
  private val end = GrainMode.END_GRAIN
  private val brick = inch(3)
  private val mortar = inch(0, 1, 4)

  private fun brick(width: Length, height: Length, mortar: Length) =
    PatternSpec.Brick("c", "m", width, height, mortar)

  private val c: BuildResult
    get() = build(Examples.c.grainMode, Examples.c.finished, Examples.c.pattern)

  @Test
  fun exampleC_panelOne() {
    val recipe = c.recipe
    val strips = recipe.panelStrips("1")
    assertEquals(List(9) { if (it % 2 == 0) brick else mortar }, strips.map { it.width })
    assertEquals(
      List(9) { if (it % 2 == 0) StripRole.BRICK else StripRole.MORTAR },
      strips.map { it.role },
    )
    assertEquals(
      List(9) { if (it % 2 == 0) "american-cherry" else "hard-maple" },
      strips.map { it.speciesId },
    )
    assertEquals((0..8).toList(), strips.map { it.seedIndex })
    assertEquals(List(9) { it % 2 }, strips.map { it.woodRole })
    assertTrue(
      strips.all { it.height == inch(1, 9, 16) && recipe.millLength(it) == inch(19, 1, 2) },
    )
    // 6-1/2 + 9-1/2 ties with 9-1/2 + 6-1/2; the leftmost boundary wins.
    assertEquals(
      Step.Split("1", listOf((0..3).toList(), (4..8).toList()), listOf("1A", "1B")),
      recipe.stepsOf<Step.Split>().single { it.panel == "1" },
    )
    for (name in listOf("1A", "1B")) {
      assertEquals(inch(1, 1, 2), recipe.flatten(name).to)
      assertEquals(
        Step.Crosscut(
          name,
          10,
          inch(1, 5, 8),
          inch(0, 1, 8),
          List(10) { "$name/$it" },
          inch(1, 1, 2),
        ),
        recipe.crosscut(name),
      )
    }
  }

  @Test
  fun exampleC_mortarPanel() {
    val recipe = c.recipe
    val boards = recipe.panelStrips("M")
    assertEquals(listOf(inch(8), inch(8)), boards.map { it.width })
    assertTrue(boards.all { it.speciesId == "hard-maple" && it.role == StripRole.MORTAR })
    assertEquals(listOf(-1, -2), boards.map { it.seedIndex })
    assertEquals(listOf(1, 1), boards.map { it.woodRole })
    assertTrue(
      boards.all { it.height == inch(0, 5, 16) && recipe.millLength(it) == inch(17, 3, 4) },
    )
    val part = recipe.mill().parts.single { it.width == inch(8) }
    assertEquals(2, part.count)
    assertEquals(listOf("MA", "MB"), part.panelNames)
    assertEquals(
      Step.Split("M", listOf(listOf(0), listOf(1)), listOf("MA", "MB")),
      recipe.stepsOf<Step.Split>().single { it.panel == "M" },
    )
    for (name in listOf("MA", "MB")) {
      assertEquals(mortar, recipe.flatten(name).to)
      assertEquals(inch(0, 1, 16), recipe.flatten(name).allowance)
      assertEquals(
        Step.Crosscut(name, 9, inch(1, 5, 8), inch(0, 1, 8), List(9) { "$name/$it" }, mortar),
        recipe.crosscut(name),
      )
    }
  }

  @Test
  fun exampleC_rowsShiftedWithMortarBetween() {
    val r = c
    assertEquals(ArrangeRule.ALTERNATE_SHIFTED_WITH_MORTAR, r.recipe.glue(r.recipe.board).rule)
    val rows = run(r).rows(r.actual.length)
    assertEquals(19, rows.size)
    val base = rows.first().placements.first()
    val shifted = setOf(2, 6, 10, 14, 18)
    rows.forEachIndexed { i, row ->
      if (i % 2 == 0) {
        assertEquals(inch(1, 1, 2), row.height, "row $i")
        assertEquals(listOf("1A/${i / 2}", "1B/${i / 2}"), row.assemblies)
      } else {
        assertEquals(mortar, row.height, "row $i")
        assertEquals(listOf("MA/${i / 2}", "MB/${i / 2}"), row.assemblies)
      }
      for (p in row.placements) {
        val (_, shift) = assertTranslation(relative(p, base), "row $i")
        assertEquals(if (i in shifted) inch(1, 5, 8) else Length.ZERO, shift, "row $i shift")
      }
    }
    assertEquals(Examples.c.finished, r.actual)
    assertTrue(r.notes.isEmpty())
  }

  @Test
  fun exampleC_face() {
    val run = run(c)
    assertEquals(
      listOf(inch(1), mortar, brick, mortar, brick, mortar, brick, mortar, inch(1)),
      run.faceColumns().map { it.second },
    )
    val mortarRow = run.boardParts().filter { it.strip.seedIndex < 0 && it.sliceIndex == 0 }
    assertEquals(
      listOf(-1, -2),
      mortarRow.sortedBy { it.shape.bounds().y0 }.map { it.strip.seedIndex },
    )
  }

  @Test
  fun exampleC_stepOrder() {
    // Every panel is glued before any is flattened, and flattened before any is cut, as in the
    // shop and the build guide's stages.
    fun Step.label(): String =
      when (this) {
        is Step.Mill -> "mill"
        is Step.Glue -> "glue $into"
        is Step.Split -> "split $panel"
        is Step.FlattenLongGrain -> "flatten $panel"
        is Step.Crosscut -> "cut $from"
        is Step.FlattenEndGrain -> "flatten end grain"
        is Step.Trim -> "trim"
        is Step.RipAssembly -> "rip $from"
        is Step.Resaw -> "resaw $from"
      }
    assertEquals(
      listOf("mill", "glue 1", "split 1", "glue M", "split M") +
        listOf("1A", "1B", "MA", "MB").map { "flatten $it" } +
        listOf("1A", "1B", "MA", "MB").map { "cut $it" } +
        listOf("glue board", "flatten end grain", "trim"),
      c.recipe.steps.map { it.label() },
    )
  }

  @Test
  fun rolesAreBricksAndContrastingMortar() {
    assertEquals(
      listOf(WoodRole("Bricks", RoleKind.MAIN), WoodRole("Mortar", RoleKind.CONTRAST)),
      c.roles,
    )
  }

  @Test
  fun brickRowsSumToLengthWhenHeightDoesNotDivideEvenly() {
    val r = build(end, dims(inch(16), inch(12)), brick(brick, inch(1, 1, 2), mortar))
    val rows = run(r).rows(r.actual.length)
    assertEquals(inch(16), r.actual.length)
    val bricks = rows.filterIndexed { i, _ -> i % 2 == 0 }.map { it.height }
    assertTrue(bricks.all { (it - bricks.first()).nanometres in -1L..0L }, "$bricks")
    assertTrue(rows.filterIndexed { i, _ -> i % 2 == 1 }.all { it.height == mortar })
  }

  @Test
  fun singleBrickRowHasNoMortarPanel() {
    // The 6" row is deeper than the default cut, so the shop saw is taken to be a deep one.
    val deep = ShopProfile(maxCutDepth = inch(8))
    val one = PatternSpec.Brick("c", "m", brick, inch(4), mortar)
    val r = build(end, dims(inch(6), inch(12)), one, deep)
    val recipe = r.recipe
    assertTrue(recipe.mill().parts.flatMap { it.strips }.none { it.seedIndex < 0 })
    assertTrue(recipe.stepsOf<Step.Glue>().none { it.into == "M" })
    assertEquals(listOf("1A", "1B"), recipe.stepsOf<Step.Crosscut>().map { it.from })
    assertTrue(recipe.stepsOf<Step.Crosscut>().all { it.count == 1 })
    assertEquals(1, run(r).rows(r.actual.length).size)
  }

  @Test
  fun brickWiderThanBoardPassesValidation() {
    // A 30" brick is allowed; it fails only because no sub-panel fits the 12" crosscut.
    assertEquals(
      CompileError.NoValidSplit("1", inch(12)),
      buildError(end, dims(inch(18), inch(12)), brick(inch(30), inch(1, 1, 2), mortar)),
    )
  }

  @Test
  fun brickInEdgeGrainFails() {
    assertEquals(
      CompileError.PatternNotAllowedInGrain(GrainMode.EDGE_GRAIN),
      buildError(GrainMode.EDGE_GRAIN, dims(inch(16), inch(8)), brick(brick, inch(1), mortar)),
    )
  }

  @Test
  fun nonPositiveDimensionsFail() {
    val d = dims(inch(16), inch(12))
    val z = Length.ZERO
    fun e(field: String) = CompileError.NonPositiveDimension(field)
    assertEquals(e("targetBrickWidth"), buildError(end, d, brick(z, inch(1), mortar)))
    assertEquals(e("targetBrickHeight"), buildError(end, d, brick(brick, z, mortar)))
    assertEquals(e("mortarWidth"), buildError(end, d, brick(brick, inch(1), z)))
  }

  @Test
  fun brickSizesAreBounded() {
    val d = dims(inch(16), inch(12))
    val q = inch(0, 1, 8)
    fun e(field: String) = CompileError.OutOfRange(field, inch(0, 1, 4), inch(36))
    assertEquals(e("targetBrickWidth"), buildError(end, d, brick(q, inch(1), mortar)))
    assertEquals(e("targetBrickHeight"), buildError(end, d, brick(brick, q, mortar)))
    val mortarRange = CompileError.OutOfRange("mortarWidth", inch(0, 1, 32), inch(36))
    assertEquals(mortarRange, buildError(end, d, brick(brick, inch(1), inch(0, 1, 64))))
    assertEquals(mortarRange, buildError(end, d, brick(brick, inch(1), inch(40))))
  }
}
