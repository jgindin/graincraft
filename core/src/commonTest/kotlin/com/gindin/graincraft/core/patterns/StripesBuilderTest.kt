package com.gindin.graincraft.core.patterns

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.message
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.fabrication.CompileError
import com.gindin.graincraft.core.fabrication.cutListOf
import com.gindin.graincraft.core.geometry.Rect2
import com.gindin.graincraft.core.recipe.ArrangeRule
import com.gindin.graincraft.core.recipe.RecipeEngine
import com.gindin.graincraft.core.recipe.Step
import com.gindin.graincraft.core.recipe.StripRole
import com.gindin.graincraft.core.recipe.View
import com.gindin.graincraft.core.shop.FlatteningTool
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.units.sum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StripesBuilderTest {
  private val edge = GrainMode.EDGE_GRAIN
  private val end = GrainMode.END_GRAIN

  private fun BuildResult.faceWidths() = run(this).faceColumns().map { it.second }

  private fun nm(l: Length) = l.nanometres.toDouble()

  @Test
  fun stripesScaleToWidth() {
    val r = build(edge, dims(inch(16), inch(10)), stripes(listOf(inch(2), inch(1), inch(2))))
    assertEquals(listOf(inch(4), inch(2), inch(4)), r.faceWidths())
    assertEquals(listOf("s0", "s1", "s2"), run(r).faceColumns().map { it.first })
    // The side trim is added to the outer strips only.
    val milled = r.recipe.panelColumns("1").map { column -> column.map { it.width }.sum() }
    assertEquals(listOf(inch(4, 1, 8), inch(2), inch(4, 1, 8)), milled)
  }

  @Test
  fun stripesRemainderGoesToWidest() {
    val r = build(edge, dims(inch(16), inch(10)), stripes(listOf(inch(1), inch(1), inch(1))))
    val widths = r.faceWidths()
    assertEquals(listOf(inch(3, 11, 32), inch(3, 21, 64), inch(3, 21, 64)), widths)
    assertEquals(inch(10), widths.sum())
  }

  private val exampleBWidths =
    listOf(
      inch(1, 1, 2),
      inch(0, 3, 4),
      inch(1, 1, 2),
      inch(0, 3, 4),
      inch(1, 1, 2),
      inch(0, 3, 4),
      inch(1, 1, 2),
    )

  @Test
  fun stripesAlreadyFittingAreUnchanged() {
    val target = dims(inch(16), inch(8, 1, 4), inch(1, 1, 4))
    val r = build(edge, target, stripes(exampleBWidths))
    assertEquals(exampleBWidths, r.faceWidths())
    assertTrue(r.recipe.panelStrips("1").all { it.role == StripRole.PLAIN })
    assertEquals(target, r.actual)
    assertTrue(r.notes.isEmpty())
  }

  @Test
  fun edgeGrainIsOneBoardOfFullLength() {
    val r = build(edge, dims(inch(16), inch(10)), stripes(listOf(inch(2), inch(1))))
    assertTrue(r.recipe.stepsOf<Step.Crosscut>().isEmpty())
    assertTrue(r.recipe.mill().parts.all { it.length == inch(18) })
    val trim = r.recipe.stepsOf<Step.Trim>().single()
    assertTrue(trim.ends)
  }

  @Test
  fun exampleB_edgeGrainStripes() {
    val r = build(Examples.b.grainMode, Examples.b.finished, Examples.b.pattern)
    val recipe = r.recipe
    assertEquals(View.EDGE_GRAIN_TOP, recipe.view)
    val strips = recipe.panelStrips("1")
    assertEquals(
      listOf(
        inch(1, 5, 8),
        inch(0, 3, 4),
        inch(1, 1, 2),
        inch(0, 3, 4),
        inch(1, 1, 2),
        inch(0, 3, 4),
        inch(1, 5, 8),
      ),
      strips.map { it.width },
    )
    val species = (Examples.b.pattern as PatternSpec.Stripes).strips.map { it.speciesId }
    assertEquals(species, strips.map { it.speciesId })
    assertTrue(strips.all { it.height == inch(1, 5, 16) })
    assertTrue(strips.all { recipe.millLength(it) == inch(18) })
    assertEquals((0..6).toList(), strips.map { it.seedIndex })
    assertTrue(strips.all { it.laminationIndex == 0 })
    assertTrue(recipe.mill().parts.none { it.laminated })
    assertTrue(recipe.mill().parts.all { it.panelNames == listOf("1") })

    val flatten = recipe.flatten("1")
    assertEquals(inch(1, 1, 4), flatten.to)
    assertEquals(inch(0, 1, 16), flatten.allowance)
    assertEquals(FlatteningTool.PLANER, flatten.tool.tool)
    assertTrue(recipe.stepsOf<Step.Crosscut>().isEmpty())
    assertTrue(recipe.stepsOf<Step.Split>().isEmpty())
    assertEquals(ArrangeRule.PANEL, recipe.glue("1").rule)
    assertEquals("1", recipe.board)
    val trim = recipe.stepsOf<Step.Trim>().single()
    assertEquals(Rect2(nm(inch(0, 1, 8)), 0.0, nm(inch(8, 3, 8)), nm(inch(1, 1, 4))), trim.keep)
    assertEquals(Examples.b.finished, r.actual)
    assertTrue(r.notes.isEmpty())
    assertEquals(exampleBWidths, r.faceWidths())
  }

  @Test
  fun exampleBRolesAreOnePerSpeciesInStripOrder() {
    val r = build(Examples.b.grainMode, Examples.b.finished, Examples.b.pattern)
    assertEquals(
      listOf(
        WoodRole("Wood 1", RoleKind.MAIN),
        WoodRole("Wood 2", RoleKind.MAIN),
        WoodRole("Wood 3", RoleKind.MAIN),
      ),
      r.roles,
    )
    assertEquals(listOf(0, 1, 2, 1, 2, 1, 0), r.recipe.panelStrips("1").map { it.woodRole })
  }

  @Test
  fun narrowStripSpeciesIsAnAccent() {
    val pattern =
      PatternSpec.Stripes(
        listOf(
          Strip("maple", inch(2)),
          Strip("padauk", inch(0, 1, 4)),
          Strip("walnut", inch(0, 1, 4)),
          Strip("maple", inch(2)),
          Strip("walnut", inch(1)),
        ),
      )
    val r = build(edge, dims(inch(16), inch(5, 1, 2)), pattern)
    // Walnut has one narrow strip and one wide one, so it is a main wood.
    assertEquals(
      listOf(RoleKind.MAIN, RoleKind.ACCENT, RoleKind.MAIN),
      r.roles.map { it.kind },
    )
    assertEquals(
      listOf(0, 1, 2, 0, 2),
      r.recipe.panelColumns("1").map { column ->
        column.single { it.laminationIndex == 0 }.woodRole
      },
    )
  }

  @Test
  fun halfInchStripIsNotAnAccent() {
    val pattern = PatternSpec.Stripes(listOf(Strip("a", inch(3, 1, 2)), Strip("b", inch(0, 1, 2))))
    val r = build(edge, dims(inch(16), inch(4)), pattern)
    assertEquals(listOf(RoleKind.MAIN, RoleKind.MAIN), r.roles.map { it.kind })
  }

  @Test
  fun stripIdsAreUnique() {
    val r = build(Examples.b.grainMode, Examples.b.finished, Examples.b.pattern)
    val ids = r.recipe.mill().parts.flatMap { it.strips }.map { it.id }
    assertEquals(ids.size, ids.toSet().size)
  }

  @Test
  fun endGrainStripeRows() {
    val r = build(end, dims(inch(16), inch(10)), stripes(listOf(inch(2), inch(1))))
    val rows = run(r).rows(r.actual.length)
    assertEquals(11, rows.size)
    val share = inch(16) / 11
    assertTrue(rows.all { it.height.nanometres - share.nanometres in -1L..1L }, "$rows")
    assertEquals(inch(16), r.actual.length)
    assertEquals(11, r.recipe.crosscut("1").count)
  }

  @Test
  fun endGrainStripeRowsAreAllTheSameWayRound() {
    val pattern =
      PatternSpec.Stripes(List(8) { Strip(if (it % 2 == 0) "walnut" else "cherry", inch(1, 1, 2)) })
    val r = build(end, dims(inch(16), inch(12)), pattern)
    val run = run(r)
    val rows = run.rows(r.actual.length)
    assertEquals(11, rows.size)
    assertEquals(ArrangeRule.SAME_WAY, r.recipe.glue(r.recipe.board).rule)
    val first = rows.first().placements.first()
    rows.forEachIndexed { i, row ->
      assertEquals(listOf("1A/$i", "1B/$i"), row.assemblies)
      for (p in row.placements) {
        val (_, shift) = assertTranslation(relative(p, first), "row $i")
        assertEquals(Length.ZERO, shift, "row $i")
      }
    }
    assertEquals(listOf(11, 11), listOf("1A", "1B").map { r.recipe.crosscut(it).count })
  }

  @Test
  fun edgeGrainSplitBoardFlattensProud() {
    val pattern =
      PatternSpec.Stripes(
        List(20) { Strip(if (it % 2 == 0) "walnut" else "cherry", inch(0, 3, 4)) },
      )
    val r = build(edge, dims(inch(18), inch(15), inch(1, 1, 4)), pattern)
    val recipe = r.recipe
    val split = recipe.stepsOf<Step.Split>().single()
    assertEquals(listOf("1A", "1B"), split.names)
    val strips = recipe.panelStrips("1")
    assertEquals(20, split.groups.sumOf { it.size })
    for (group in split.groups) {
      assertTrue(group.map { strips[it].width }.sum() <= inch(13))
    }
    for (name in split.names) {
      assertEquals(inch(1, 9, 32), recipe.flatten(name).to)
      assertEquals(inch(0, 1, 32), recipe.flatten(name).allowance)
    }
    assertTrue(strips.all { it.height == inch(1, 5, 16) })
    assertEquals(listOf("1A", "1B"), recipe.glue(recipe.board).placements.map { it.assembly })
    assertEquals(inch(15, 1, 4), strips.map { it.width }.sum())
    // Trimming to the thickness takes off the 1/32" left proud for levelling the joint.
    assertEquals(nm(inch(1, 1, 4)), recipe.stepsOf<Step.Trim>().single().keep.y1)
    assertEquals(20, run(r).boardParts().size)
  }

  @Test
  fun shortPanelIsLengthenedToMinimum() {
    // Three 2" rows: (1-5/8 + 1/8) x 3 + 2" of trim is 7-1/4", under the 12" minimum.
    val r = build(end, dims(inch(6), inch(8)), stripes(listOf(inch(4), inch(4)), inch(2)))
    assertEquals(3, r.recipe.crosscut("1").count)
    assertEquals(listOf(inch(12)), r.recipe.mill().parts.map { it.length }.distinct())
  }

  @Test
  fun shortEdgeGrainPanelIsLengthenedToMinimum() {
    val r = build(edge, dims(inch(6), inch(8), inch(1, 1, 4)), stripes(listOf(inch(4), inch(4))))
    assertEquals(listOf(inch(12)), r.recipe.mill().parts.map { it.length }.distinct())
  }

  @Test
  fun minimumPanelLengthComesFromTheProfile() {
    val profile = ShopProfile(minPanelLength = inch(20))
    val r = build(end, dims(inch(6), inch(8)), stripes(listOf(inch(4), inch(4)), inch(2)), profile)
    assertTrue(r.recipe.mill().parts.all { it.length == inch(20) })
  }

  @Test
  fun rowTallerThanTheCutDepthFails() {
    val profile = ShopProfile(maxCutDepth = inch(1, 1, 4))
    val widths = listOf(inch(4), inch(4))
    val error = outcome(end, dims(inch(16), inch(8)), stripes(widths, inch(2)), profile)
    assertEquals(
      BuildOutcome.Failed(
        CompileError.CutTooDeep("crosscutting panel 1 into slices", inch(2), inch(1, 1, 4)),
      ),
      error,
    )
  }

  @Test
  fun noValidSplitIsAnError() {
    assertEquals(
      CompileError.NoValidSplit("1", inch(12)),
      buildError(
        end,
        dims(inch(18), inch(14)),
        PatternSpec.Stripes(listOf(Strip("walnut", inch(14)))),
      ),
    )
  }

  @Test
  fun wideEdgeGrainStripIsLaminated() {
    val pattern =
      PatternSpec.Stripes(
        listOf(
          Strip("walnut", inch(1, 1, 2)),
          Strip("hard-maple", inch(2, 1, 2)),
          Strip("walnut", inch(1, 1, 2)),
        ),
      )
    val r = build(edge, dims(inch(16), inch(5, 1, 2), inch(1, 1, 4)), pattern)
    val wide = r.recipe.panelStrips("1").filter { it.seedIndex == 1 }
    assertEquals(listOf(0, 1), wide.map { it.laminationIndex })
    assertEquals(listOf(inch(1, 1, 4), inch(1, 1, 4)), wide.map { it.width })
    val part = r.recipe.mill().parts.single { it.laminated }
    assertEquals(2, part.count)
    assertEquals(inch(1, 1, 4), part.width)
    assertEquals(wide, part.strips)
    val board = run(r).boardParts().filter { it.strip.seedIndex == 1 }.map { it.shape.bounds() }
    assertEquals(nm(inch(1, 1, 2)), board.minOf { it.x0 })
    assertEquals(4, run(r).boardParts().size)
  }

  @Test
  fun outerStripIsLaminatedOnItsMilledWidth() {
    // Finished 1-3/4 is milled 1-7/8 with the side trim, too thick for one 8/4 board.
    val pattern =
      PatternSpec.Stripes(
        listOf(
          Strip("walnut", inch(1, 3, 4)),
          Strip("hard-maple", inch(1, 1, 2)),
          Strip("walnut", inch(1, 3, 4)),
        ),
      )
    val r = build(edge, dims(inch(16), inch(5), inch(1, 1, 4)), pattern)
    val parts = run(r).boardParts()
    val outer = parts.filter { it.strip.seedIndex == 0 }.sortedBy { it.strip.laminationIndex }
    assertEquals(listOf(0, 1), outer.map { it.strip.laminationIndex })
    // The glue line is at half the milled width from the untrimmed edge: 15/16 - 1/8.
    assertEquals(nm(inch(0, 13, 16)), outer[0].shape.bounds().x1, 1e-6)
    assertEquals(nm(inch(1, 3, 4)), outer[1].shape.bounds().x1, 1e-6)
    assertEquals(1, parts.count { it.strip.seedIndex == 1 })
    assertEquals(2, parts.count { it.strip.seedIndex == 2 })
  }

  @Test
  fun oddLaminationGivesTheExtraNanometreToTheFirstHalf() {
    // The cherry strip is milled 2-9/64 (2-1/64 plus the side trim): an odd number of
    // nanometres, since 1/64" is 396,875 nm.
    val pattern =
      PatternSpec.Stripes(listOf(Strip("walnut", inch(2)), Strip("cherry", inch(2, 1, 64))))
    val r = build(edge, dims(inch(16), inch(4, 1, 64), inch(1, 1, 4)), pattern)
    val milled = inch(2, 9, 64).nanometres
    assertEquals(1L, milled % 2)
    val cherry = r.recipe.panelStrips("1").filter { it.seedIndex == 1 }
    assertEquals(listOf(Length((milled + 1) / 2), Length(milled / 2)), cherry.map { it.width })
    // The walnut, milled 2-1/8, is laminated too, from two equal boards.
    assertEquals(3, r.recipe.mill().parts.count { it.laminated })
    run(r)
  }

  @Test
  fun laminatedStripsStayTogetherInASplit() {
    val r = build(edge, dims(inch(18), inch(15), inch(1, 1, 4)), stripes(List(6) { inch(2, 1, 2) }))
    val recipe = r.recipe
    val split = recipe.stepsOf<Step.Split>().single()
    val parts = recipe.panelStrips("1")
    assertEquals(12, parts.size)
    assertEquals(listOf(0..5, 6..11), split.groups.map { it.first()..it.last() })
    assertEquals(listOf(0, 1, 2), split.groups[0].map { parts[it].seedIndex }.distinct())
    run(r)
  }

  @Test
  fun largestBoundedStripesBoardRunsUnderThePartGuard() {
    // 768 strips of 1/32" across 24", in 144 rows of 1/4" along 36": the most parts any bounded
    // phase 1 design makes, so no valid design reaches the engine's guard.
    val pattern = stripes(List(768) { inch(0, 1, 32) }, rowHeight = inch(0, 1, 4))
    val r = build(end, dims(inch(36), inch(24), inch(0, 3, 4)), pattern)
    val run = run(r)
    assertEquals(768 * 144, run.boardParts().size)
    val total = run.assemblies.values.sumOf { it.parts.size }
    assertTrue(total < RecipeEngine.MAX_PARTS, "$total parts")
  }

  @Test
  fun emptyStripsFail() {
    assertEquals(
      CompileError.NoStrips,
      buildError(edge, dims(inch(16), inch(8)), PatternSpec.Stripes(emptyList())),
    )
  }

  @Test
  fun zeroWidthStripFails() {
    assertEquals(
      CompileError.NonPositiveWidth(1),
      buildError(edge, dims(inch(16), inch(8)), stripes(listOf(inch(1), Length.ZERO))),
    )
  }

  @Test
  fun outOfRangeLengthWidthThickness() {
    val p = stripes(listOf(inch(1)))
    assertEquals(
      CompileError.OutOfRange("length", inch(6), inch(36)),
      buildError(end, dims(inch(40), inch(8)), p),
    )
    assertEquals(
      CompileError.OutOfRange("width", inch(4), inch(24)),
      buildError(end, dims(inch(16), inch(3)), p),
    )
    assertEquals(
      CompileError.OutOfRange("thickness", inch(0, 3, 4), inch(3)),
      buildError(end, dims(inch(16), inch(8), inch(0, 1, 2)), p),
    )
  }

  @Test
  fun rangeErrorsReportLengthFirst() {
    assertEquals(
      CompileError.OutOfRange("length", inch(6), inch(36)),
      buildError(end, dims(inch(2), inch(30), inch(5)), stripes(listOf(inch(1)))),
    )
  }

  @Test
  fun rowHeightIsBounded() {
    val d = dims(inch(16), inch(12))
    assertEquals(
      CompileError.NonPositiveDimension("rowHeight"),
      buildError(end, d, stripes(listOf(inch(1)), rowHeight = Length.ZERO)),
    )
    assertEquals(
      CompileError.OutOfRange("rowHeight", inch(0, 1, 4), inch(36)),
      buildError(end, d, stripes(listOf(inch(1)), rowHeight = inch(0, 1, 8))),
    )
  }

  @Test
  fun microscopicStripFails() {
    assertEquals(
      CompileError.StripOutOfRange(0, inch(0, 1, 32), inch(36)),
      buildError(edge, dims(inch(16), inch(8)), stripes(listOf(Length.inchesApprox(1e-6)))),
    )
  }

  @Test
  fun threeHundredInchStripFailsInsteadOfOverflowing() {
    assertEquals(
      CompileError.StripOutOfRange(1, inch(0, 1, 32), inch(36)),
      buildError(edge, dims(inch(16), inch(24)), stripes(listOf(inch(1), inch(300)))),
    )
  }

  @Test
  fun thirtySecondInchStripIsAllowed() {
    val r = build(edge, dims(inch(16), inch(8)), stripes(listOf(inch(3), inch(0, 1, 32), inch(3))))
    assertTrue(r.faceWidths().all { it >= inch(0, 1, 32) })
  }

  @Test
  fun stripThatScalesBelowTheMinimumFails() {
    // 1/32" next to two 36" strips, scaled down to 4" wide, would round to nothing.
    assertEquals(
      CompileError.StripOutOfRange(1, inch(0, 1, 32), inch(36)),
      buildError(
        edge,
        dims(inch(16), inch(4)),
        stripes(listOf(inch(36), inch(0, 1, 32), inch(36))),
      ),
    )
  }

  @Test
  fun exampleG_faceGrainStripes() {
    val g = Examples.exampleG
    val r = build(g.grainMode, g.finished, g.pattern)
    val recipe = r.recipe
    assertEquals(View.FACE_GRAIN_TOP, recipe.view)
    val parts = recipe.mill().parts
    assertEquals(listOf("black-walnut", "hard-maple"), parts.map { it.speciesId })
    assertEquals(listOf(2, 1), parts.map { it.count })
    assertEquals(listOf(inch(3, 1, 8), inch(5)), parts.map { it.width })
    assertTrue(parts.all { it.height == inch(0, 13, 16) })
    assertTrue(parts.all { it.length == inch(18) })
    assertTrue(parts.none { it.laminated })
    val cut = cutListOf(recipe, ShopProfile())
    assertEquals(listOf(Nominal.FOUR_QUARTER, Nominal.FOUR_QUARTER), cut.map { it.stock })

    val strips = recipe.panelStrips("1")
    assertEquals(listOf(inch(3, 1, 8), inch(5), inch(3, 1, 8)), strips.map { it.width })
    assertEquals(listOf(false, true, false), strips.map { it.heartUp })
    assertTrue(recipe.stepsOf<Step.Split>().isEmpty())
    assertEquals(ArrangeRule.PANEL, recipe.glue("1").rule)
    val flatten = recipe.flatten("1")
    assertEquals(inch(0, 3, 4), flatten.to)
    assertEquals(inch(0, 1, 16), flatten.allowance)
    assertEquals(FlatteningTool.PLANER, flatten.tool.tool)
    assertEquals("1", recipe.board)
    val trim = recipe.stepsOf<Step.Trim>().single()
    assertEquals(Rect2(nm(inch(0, 1, 8)), 0.0, nm(inch(11, 1, 8)), nm(inch(0, 3, 4))), trim.keep)
    assertTrue(trim.ends)
    assertEquals(g.finished, r.actual)
    assertEquals(listOf(inch(3), inch(5), inch(3)), r.faceWidths())
  }

  @Test
  fun exampleI_faceGrainTooThick() {
    val i = Examples.exampleI
    val error = buildError(i.grainMode, i.finished, i.pattern)
    assertEquals(CompileError.FaceGrainTooThick(inch(1, 13, 16), inch(1, 3, 4)), error)
    assertEquals(
      "A face-grain board this thick needs stock 1-13/16\" thick, thicker than your thickest, " +
        "1-3/4\".",
      error.message(Examples.fmt),
    )
    // At 1-11/16" it fits the 8/4 stock exactly.
    val fits = i.finished.copy(thickness = inch(1, 11, 16))
    assertEquals(View.FACE_GRAIN_TOP, build(i.grainMode, fits, i.pattern).recipe.view)
  }

  @Test
  fun faceGrainNarrowStripsLieFlatAndAlternate() {
    val face = GrainMode.FACE_GRAIN
    val pattern = stripes(listOf(inch(4), inch(0, 1, 4), inch(4), inch(0, 1, 4)))
    val r = build(face, dims(inch(16), inch(8, 1, 2), inch(0, 3, 4)), pattern)
    val strips = r.recipe.panelStrips("1")
    assertEquals(listOf(false, true, false, true), strips.map { it.heartUp })
    assertTrue(strips.all { it.height == inch(0, 13, 16) })
  }

  @Test
  fun edgeAndEndGrainStripsHaveNoHeartSide() {
    val p = stripes(listOf(inch(2), inch(1)))
    for (mode in listOf(edge, end)) {
      val r = build(mode, dims(inch(16), inch(10)), p)
      assertTrue(r.recipe.mill().parts.flatMap { it.strips }.all { it.heartUp == null })
    }
  }

  /** Sixteen 1" strips on an 18 × 16 board, too wide for the 12" planer. */
  private val wide = stripes(List(16) { inch(1) })

  @Test
  fun splitBoardIsMilledThickEnoughToBeJoinedProud() {
    for (allowance in listOf(Length.ZERO, inch(0, 1, 64), inch(0, 1, 32))) {
      val profile = ShopProfile(edgeGrainFlattenAllowance = allowance)
      val r = build(edge, dims(inch(18), inch(16)), wide, profile)
      assertTrue(r.recipe.mill().parts.flatMap { it.strips }.all { it.height == inch(1, 17, 32) })
      run(r)
    }
    // More than the joint needs stays as it was set.
    val r = build(edge, dims(inch(18), inch(16)), wide, ShopProfile())
    assertEquals(inch(1, 9, 16), r.recipe.mill().parts.first().strips.first().height)
  }

  @Test
  fun unsplitBoardKeepsASmallAllowance() {
    val profile = ShopProfile(edgeGrainFlattenAllowance = Length.ZERO)
    val r = build(edge, dims(inch(18), inch(8)), stripes(List(8) { inch(1) }), profile)
    assertEquals(inch(1, 1, 2), r.recipe.mill().parts.first().strips.first().height)
    run(r)
  }

  @Test
  fun splitFaceGrainBoardNeedsStockForTheProudJoint() {
    // 1-3/4" stock makes a 1-3/4" board only while it is not split.
    val profile = ShopProfile(edgeGrainFlattenAllowance = Length.ZERO)
    val thick = dims(inch(18), inch(16), inch(1, 3, 4))
    val error = outcome(GrainMode.FACE_GRAIN, thick, stripes(List(4) { inch(4) }), profile)
    assertEquals(
      BuildOutcome.Failed(CompileError.FaceGrainTooThick(inch(1, 25, 32), inch(1, 3, 4))),
      error,
    )
  }
}
