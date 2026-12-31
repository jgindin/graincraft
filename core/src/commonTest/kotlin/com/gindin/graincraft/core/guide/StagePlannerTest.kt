package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.Examples.inch
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.EdgeProfile
import com.gindin.graincraft.core.design.EdgeTreatments
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.JuiceGroove
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.fabrication.cutListOf
import com.gindin.graincraft.core.layout.layoutOf
import com.gindin.graincraft.core.patterns.build
import com.gindin.graincraft.core.patterns.mill
import com.gindin.graincraft.core.patterns.run
import com.gindin.graincraft.core.recipe.ArrangeRule
import com.gindin.graincraft.core.recipe.Step
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StagePlannerTest {
  private val woods = Woods(emptyList())

  /**
   * The guide for a design, from its pattern's recipe run. The shop packet tests hold the whole
   * guide for examples A, B and C and their variations.
   */
  private fun stages(design: BoardDesign, profile: ShopProfile = ShopProfile()): List<Stage> {
    val result = build(design.grainMode, design.finished, design.pattern, profile)
    val parts = cutListOf(result.recipe, profile)
    return planStages(
      design,
      run(result),
      parts,
      woods,
      profile,
      Examples.fmt,
    )
  }

  private val splitB = ShopProfile(planerMaxWidth = inch(6))

  private fun List<Stage>.of(kind: StageKind): Stage = single { it.kind == kind }

  private fun Stage.text(): String = (stepTexts + callouts.map { it.text }).joinToString("\n")

  @Test
  fun endGrainAlwaysWarnsAgainstThePlaner() {
    val flatten =
      stages(Examples.a, ShopProfile(planerMaxWidth = inch(24)))
        .of(
          StageKind.FLATTEN_BOARD,
        )
    assertTrue(
      flatten.callouts.any { it.kind == CalloutKind.WARNING && "planer" in it.text },
      "callouts were ${flatten.callouts}",
    )
  }

  @Test
  fun acetoneOnlyWithOilyWoods() {
    val teak =
      Examples.design(
        GrainMode.EDGE_GRAIN,
        Examples.b.finished,
        PatternSpec.Stripes(
          listOf(
            Strip("teak", inch(2)),
            Strip("hard-maple", inch(2)),
            Strip("teak", inch(2)),
            Strip("hard-maple", inch(2, 1, 4)),
          ),
        ),
      )
    assertTrue("acetone" in stages(teak).of(StageKind.PREPARE).text())
    assertFalse("acetone" in stages(Examples.a).of(StageKind.PREPARE).text())
  }

  @Test
  fun bleedingWoodsAreWipedPromptly() {
    val padauk =
      Examples.design(
        GrainMode.EDGE_GRAIN,
        Examples.b.finished,
        PatternSpec.Stripes(
          listOf(Strip("african-padauk", inch(4)), Strip("hard-maple", inch(4, 1, 4))),
        ),
      )
    assertTrue("squeeze-out" in stages(padauk).of(StageKind.PREPARE).text())
    assertFalse("squeeze-out" in stages(Examples.a).of(StageKind.PREPARE).text())
  }

  @Test
  fun edgeGrainStageList() {
    val stages = stages(Examples.b)
    assertEquals(
      listOf(
        StageKind.MILL,
        StageKind.PREPARE,
        StageKind.GLUE_PANELS,
        StageKind.FLATTEN_PANELS,
        StageKind.TRIM,
        StageKind.FINISH,
      ),
      stages.map { it.kind },
    )
    assertEquals((1..6).toList(), stages.map { it.number })
  }

  @Test
  fun endGrainStageListWithEdgeDetails() {
    val design = Examples.a.copy(edges = EdgeTreatments(fingerGrips = true))
    val stages = stages(design)
    assertEquals(
      listOf(
        StageKind.MILL,
        StageKind.PREPARE,
        StageKind.GLUE_PANELS,
        StageKind.FLATTEN_PANELS,
        StageKind.CROSSCUT,
        StageKind.ARRANGE_AND_GLUE,
        StageKind.FLATTEN_BOARD,
        StageKind.TRIM,
        StageKind.EDGE_DETAILS,
        StageKind.FINISH,
      ),
      stages.map { it.kind },
    )
    assertEquals((1..10).toList(), stages.map { it.number })
  }

  @Test
  fun edgeGrainGluesUpTheBoardLeftToRight() {
    val glue = stages(Examples.b).of(StageKind.GLUE_PANELS)
    val table = glue.steps.filterIsInstance<StageStep.Table>().single()
    assertEquals(
      """Glue up the board, left to right. It is 8-1/2" wide, with strips 1-5/16" tall and """ +
        "18\" long.",
      table.intro,
    )
    assertEquals(
      listOf(
        "Black Walnut",
        "Hard Maple",
        "Black Cherry",
        "Hard Maple",
        "Black Cherry",
        "Hard Maple",
        "Black Walnut",
      ),
      table.rows.map { it[1] },
    )
  }

  @Test
  fun millListsPartsAndLeavesBuyingToTheShoppingList() {
    val text = stages(Examples.a).of(StageKind.MILL).text()
    assertFalse("BF" in text, text)
    assertFalse("Buy" in text, text)
    assertTrue("""1-1/2" × 1-9/16" × 23"""" in text, text)
    assertTrue("8/4" in text, text)
  }

  @Test
  fun crosscutStepsNameCountAndThickness() {
    val steps = stages(Examples.a).of(StageKind.CROSSCUT).stepTexts
    for (panel in listOf("1A", "1B")) {
      assertTrue(
        steps.any { panel in it && "12 slices" in it && "1-5/8\"" in it },
        "no crosscut step for $panel in $steps",
      )
    }
  }

  @Test
  fun crosscutIncludesMortarPanels() {
    val steps = stages(Examples.c).of(StageKind.CROSSCUT).stepTexts
    for (panel in listOf("MA", "MB")) {
      assertTrue(steps.any { panel in it && "9 slices" in it }, "no step for $panel in $steps")
    }
  }

  @Test
  fun arrangeMentionsRotationAndMortar() {
    val a = stages(Examples.a).of(StageKind.ARRANGE_AND_GLUE).text()
    assertTrue("every other row" in a && "180°" in a, a)
    val c = stages(Examples.c).of(StageKind.ARRANGE_AND_GLUE).text()
    assertTrue("mortar row" in c, c)
    assertTrue("1-5/8\"" in c && "shift" in c.lowercase(), c)
  }

  @Test
  fun shortEdgeGrainBoardIsTrimmedToItsFinishedLength() {
    // A 6" board is milled 12" long for the shop's minimum, so 3" comes off each end.
    val design = Examples.b.copy(finished = Examples.b.finished.copy(length = inch(6)))
    val text = stages(design).of(StageKind.TRIM).text()
    assertTrue("6\" long, taking 3\" from each end" in text, text)
    val result = build(design.grainMode, design.finished, design.pattern, ShopProfile())
    assertEquals(inch(12), result.recipe.mill().parts.first().length)
    assertEquals(inch(6), layoutOf(run(result), result.actual).size.length)
  }

  @Test
  fun trimEndGrainIsSidesOnly() {
    val text = stages(Examples.c).of(StageKind.TRIM).text()
    assertTrue("12\" wide" in text, text)
    // Panel 1 starts 2" outside the finished width; every other brick row shifts 1-5/8" right.
    assertTrue("2\" from the left side and 3-5/8\" from the right" in text, text)
  }

  @Test
  fun edgeDetailsOrder() {
    val design =
      Examples.b.copy(
        edges =
          EdgeTreatments(
            cornerRadius = inch(0, 1, 2),
            edgeProfile = EdgeProfile.ROUNDOVER,
            edgeProfileSize = inch(0, 1, 4),
            juiceGroove = JuiceGroove(inch(0, 1, 2), inch(0, 1, 4), inch(0, 3, 4)),
            fingerGrips = true,
            feet = true,
          ),
      )
    val stages = stages(design)
    val details = stages.of(StageKind.EDGE_DETAILS).stepTexts
    val order =
      listOf("juice groove", "corner", "roundover", "finger grips").map { word ->
        details.indexOfFirst { word in it.lowercase() }
      }
    assertTrue(order.all { it >= 0 } && order == order.sorted(), "steps were $details")
    assertTrue("feet" in stages.of(StageKind.FINISH).stepTexts.last())
    assertTrue(details.none { "feet" in it })
  }

  @Test
  fun diagramsForGlueCrosscutAndArrange() {
    val stages = stages(Examples.a)
    for (kind in listOf(StageKind.GLUE_PANELS, StageKind.CROSSCUT, StageKind.ARRANGE_AND_GLUE)) {
      assertNotNull(stages.of(kind).diagram, "no diagram for $kind")
    }
  }

  @Test
  fun glueDiagramHasOneBoxPerStrip() {
    val diagram = assertNotNull(stages(Examples.c).of(StageKind.GLUE_PANELS).diagram)
    val strips = diagram.elements.filterIsInstance<DiagramElement.Box>().filter { it.fill != null }
    // Panel 1 has 9 strips and the mortar panel 2 boards; the legend is not drawn in the diagram.
    assertEquals(9 + 2, strips.size)
  }

  @Test
  fun crosscutDiagramDrawsOneDashedLinePerSlice() {
    val diagram = assertNotNull(stages(Examples.a).of(StageKind.CROSSCUT).diagram)
    val dashed = diagram.elements.filterIsInstance<DiagramElement.Line>().count { it.dashed }
    assertEquals(12, dashed)
  }

  @Test
  fun arrangeDiagramHatchesRotatedRows() {
    val diagram = assertNotNull(stages(Examples.a).of(StageKind.ARRANGE_AND_GLUE).diagram)
    val boxes = diagram.elements.filterIsInstance<DiagramElement.Box>()
    // 12 rows of 8 cells; the six rotated rows are hatched.
    assertEquals(96, boxes.size)
    assertEquals(48, boxes.count { it.hatched })
  }

  @Test
  fun splitEdgeGrainJoinsAndLevelsAfterFlattening() {
    val flatten = stages(Examples.b, splitB).of(StageKind.FLATTEN_PANELS)
    assertEquals(
      listOf(
        "Flatten 1A and 1B with the thickness planer to 1-9/32\".",
        "Glue the sub-panels together edge to edge, in order.",
        "Level the joint to 1-1/4\" with a hand plane or sander.",
      ),
      flatten.stepTexts,
    )
  }

  private val basketweave by lazy { stages(Examples.f) }

  @Test
  fun twoGenerationStagesRepeatKindsInOrderAndNumberSequentially() {
    assertEquals(
      listOf(
        StageKind.MILL,
        StageKind.PREPARE,
        StageKind.GLUE_PANELS,
        StageKind.FLATTEN_PANELS,
        StageKind.RIP_ASSEMBLY,
        StageKind.GLUE_PANELS,
        StageKind.CROSSCUT,
        StageKind.ARRANGE_AND_GLUE,
        StageKind.FLATTEN_BOARD,
        StageKind.TRIM,
        StageKind.FINISH,
      ),
      basketweave.map { it.kind },
    )
    assertEquals((1..11).toList(), basketweave.map { it.number })
  }

  @Test
  fun basketweavePanelOneIsSplitForThePlanerOnly() {
    val glue = basketweave.first { it.kind == StageKind.GLUE_PANELS }
    assertEquals("Glue up panel 1", glue.title)
    assertTrue(
      "Panel 1 is made as 2 sub-panels (1A and 1B), each narrow enough for the thickness " +
        "planer." in glue.stepTexts,
      glue.text(),
    )
  }

  @Test
  fun basketweaveRipStageRipsEachSubPanelIntoSticks() {
    val rip = basketweave.of(StageKind.RIP_ASSEMBLY)
    assertEquals("Rip panel 1 into sticks", rip.title)
    val text = rip.text()
    assertTrue("cured" in text, text)
    assertTrue("Set the rip fence 1-1/2\" from the blade" in text, text)
    assertTrue("Rip sub-panel 1A into 5 sticks, each 1-1/2\" × 1-1/2\"." in rip.stepTexts, text)
    assertTrue("Rip sub-panel 1B into 5 sticks, each 1-1/2\" × 1-1/2\"." in rip.stepTexts, text)
    assertTrue(rip.callouts.any { it.kind == CalloutKind.WARNING }, text)
  }

  @Test
  fun basketweavePanelTwoIsGluedWithCaulsAndSandedNotFlattened() {
    val glue = basketweave.filter { it.kind == StageKind.GLUE_PANELS }[1]
    assertEquals("Glue up panel 2", glue.title)
    val text = glue.text()
    assertTrue("Turn every other stick (sticks 2, 4, 6, …) 90° about its length" in text, text)
    assertTrue("on a flat surface, with cauls" in text, text)
    assertTrue(
      "Glue panel 2 as 2 sub-panels, each narrow enough for the crosscut: 2A from sticks 1–5, " +
        "7-1/2\" wide and 2B from sticks 6–10, 7-1/2\" wide." in glue.stepTexts,
      text,
    )
    assertTrue("Each is 1-1/2\" thick and 19-1/2\" long." in text, text)
    assertTrue(
      "Dry-fit the sticks in the order laid out, with the clamps and cauls set, before you " +
        "spread any glue." in glue.stepTexts,
      text,
    )
    assertTrue("sand both faces flush" in text, text)
    assertTrue("Do not flatten the sub-panels" in text, text)
    // The diagram is panel 2's cross-section: 10 cells of 3 strips, the 5 turned ones hatched.
    val diagram = assertNotNull(glue.diagram)
    val boxes = diagram.elements.filterIsInstance<DiagramElement.Box>()
    assertEquals(30, boxes.size)
    assertEquals(15, boxes.count { it.hatched })
    assertTrue(boxes.filter { it.hatched }.all { it.w > it.h })
    assertTrue(boxes.filter { !it.hatched }.all { it.w < it.h })
    val labels = diagram.elements.filterIsInstance<DiagramElement.Text>().map { it.text }
    assertTrue("Hatched sticks are turned 90°." in labels, "$labels")
  }

  @Test
  fun basketweaveSlicesPanelTwoAndShiftsEveryOtherRow() {
    val cut = basketweave.of(StageKind.CROSSCUT)
    assertTrue("Cut 10 slices 1-5/8\" thick from sub-panel 2A." in cut.stepTexts, cut.text())
    assertTrue("Cut 10 slices 1-5/8\" thick from sub-panel 2B." in cut.stepTexts, cut.text())
    val arrange = basketweave.of(StageKind.ARRANGE_AND_GLUE)
    assertTrue(
      "Make each row from one slice of each sub-panel, side by side in order: 2A and 2B." in
        arrange.stepTexts,
      arrange.text(),
    )
    assertTrue(
      arrange.stepTexts.any {
        it.startsWith("Shift every other row (rows 2, 4, 6, …) 1-1/2\" across")
      },
      arrange.text(),
    )
  }

  @Test
  fun aPanelGluedFromRippedSticksIsAStageOfItsOwn() {
    // Panel 2 glued as a plain panel: neither milled strips nor flattened panels go into it.
    val f = build(Examples.f.grainMode, Examples.f.finished, Examples.f.pattern)
    val steps =
      f.recipe.steps.map {
        if (it is Step.Glue && it.into == "2") it.copy(rule = ArrangeRule.PANEL) else it
      }
    val recipe = f.recipe.copy(steps = steps)
    val profile = ShopProfile()
    val parts = cutListOf(recipe, profile)
    val stages =
      planStages(
        Examples.f,
        run(f.copy(recipe = recipe)),
        parts,
        woods,
        profile,
        Examples.fmt,
      )
    assertEquals(basketweave.map { it.kind }, stages.map { it.kind })
    assertEquals((1..11).toList(), stages.map { it.number })
    assertEquals("Glue up panel 2", stages.filter { it.kind == StageKind.GLUE_PANELS }[1].title)
  }

  @Test
  fun basketweaveOfOneCellSubPanelsHasNoRipStage() {
    val stages = stages(Examples.f, ShopProfile(planerMaxWidth = inch(2)))
    assertTrue(stages.none { it.kind == StageKind.RIP_ASSEMBLY })
    val glue = stages.filter { it.kind == StageKind.GLUE_PANELS }[1]
    assertEquals("Glue up panel 2", glue.title)
    assertEquals((1..stages.size).toList(), stages.map { it.number })
  }

  private val pixelGrid by lazy { stages(Examples.g) }

  @Test
  fun pixelGridGluesEachPanelAsItsSubPanels() {
    assertEquals(
      listOf(
        StageKind.MILL,
        StageKind.PREPARE,
        StageKind.GLUE_PANELS,
        StageKind.FLATTEN_PANELS,
        StageKind.CROSSCUT,
        StageKind.ARRANGE_AND_GLUE,
        StageKind.FLATTEN_BOARD,
        StageKind.TRIM,
        StageKind.FINISH,
      ),
      pixelGrid.map { it.kind },
    )
    val glue = pixelGrid.of(StageKind.GLUE_PANELS)
    assertEquals("Glue up the panels", glue.title)
    val steps = glue.stepTexts
    for (panel in 1..3) {
      assertTrue(
        "Panel $panel is made as 2 sub-panels (${panel}A and ${panel}B), each narrow enough " +
          "for the thickness planer and the crosscut." in steps,
        glue.text(),
      )
    }
    // Each panel's strips are numbered from its own first strip.
    assertTrue(
      steps.any { it.startsWith("Glue up sub-panel 2A from strips 1–3, left to right.") },
      glue.text(),
    )
    assertTrue(
      steps.any { it.startsWith("Glue up sub-panel 2B from strips 4–6, left to right.") },
      glue.text(),
    )
    // A sub-panel of one strip names it alone.
    assertTrue(
      steps.any { it.startsWith("Glue up sub-panel 3B from strip 2: Black Walnut") },
      glue.text(),
    )
  }

  @Test
  fun pixelGridListsTheRowsEachPanelMakes() {
    val cut = pixelGrid.of(StageKind.CROSSCUT)
    assertTrue("Cut 4 slices 1-5/8\" thick from sub-panel 2A." in cut.stepTexts, cut.text())
    assertTrue("Cut 2 slices 1-5/8\" thick from sub-panel 3B." in cut.stepTexts, cut.text())
    val arrange = pixelGrid.of(StageKind.ARRANGE_AND_GLUE)
    val steps = arrange.stepTexts
    assertTrue(
      "Make each row from one slice of each of its panel's sub-panels, side by side in order: " +
        "A and B. A turned row is turned as a whole, so its slices go in the other order." in steps,
      arrange.text(),
    )
    assertTrue(
      "Glue the rows into a block 15\" long and 12-1/4\" wide; the sides are trimmed later." in
        steps,
      arrange.text(),
    )
    val trim = pixelGrid.of(StageKind.TRIM)
    assertTrue(
      "Trim both sides to make the board 12\" wide, taking 1/8\" from each side." in trim.stepTexts,
      trim.text(),
    )
    val labels =
      assertNotNull(arrange.diagram).elements.filterIsInstance<DiagramElement.Text>().map {
        it.text
      }
    assertTrue("Hatched rows are rotated 180°." in labels, "$labels")
  }

  @Test
  fun pixelGridPanelsAreNamedAsPanelsInTheGlueDiagram() {
    // A 12" planer and crosscut take a 6-1/4" grid whole, so the panels are 1, 2 and 3 unsplit.
    val small =
      Examples.g.copy(
        finished = Examples.g.finished.copy(width = inch(6), length = inch(7, 1, 2)),
      )
    val glue = stages(small).of(StageKind.GLUE_PANELS)
    val labels =
      assertNotNull(glue.diagram).elements.filterIsInstance<DiagramElement.Text>().map { it.text }
    assertEquals(listOf("Panel 1", "Panel 2", "Panel 3"), labels.take(3))
    assertTrue(glue.stepTexts.any { it.startsWith("Glue up panel 2, left to right.") }, glue.text())
  }

  @Test
  fun chaoticListsEachRowsTurnAndShift() {
    val arrange = stages(Examples.h).of(StageKind.ARRANGE_AND_GLUE)
    val steps = arrange.stepTexts
    assertTrue(
      "Make each row from one slice of each sub-panel, side by side in order: 1A and 1B." in steps,
      arrange.text(),
    )
    assertTrue(
      "Lay the rows in order from one end, each centred across the block and then shifted as " +
        "listed, left and right as panel 1 was glued up. A turned row is turned end for end as " +
        "a whole, so its slices go in the other order." in steps,
      arrange.text(),
    )
    // Example H's draws: row 1 unturned +8/16, row 2 turned −15/16, row 5 turned +1.
    val rows = arrange.steps.filterIsInstance<StageStep.Table>().single().rows
    assertEquals(listOf("5", "Yes, 180°", "1\" right"), rows[4])
    assertEquals(listOf("8", "Yes, 180°", "5/16\" left"), rows[7])
    assertTrue(
      "Glue the rows into a block 12\" long and 16-3/16\" wide, measured across the outermost " +
        "tips; the sides are trimmed later." in steps,
      arrange.text(),
    )
    // Panel 1 is 14-1/4" wide, 1-1/8" over the board on each side. The rows shift at most 15/16"
    // left and 1" right from there.
    val trim = stages(Examples.h).of(StageKind.TRIM)
    assertTrue(
      """Trim both sides to make the board 12" wide, taking 2-1/16" from the left side and """ +
        """2-1/8" from the right, each measured from that side's outermost tip, left and """ +
        "right as panel 1 was glued up." in trim.stepTexts,
      trim.text(),
    )
  }

  @Test
  fun basketweaveTrimIsMeasuredFromTheShiftedRowsTips() {
    // A 24 × 16 board has 11 cells across a row, 1-1/2" each: rows start 1-3/4" and 1/4" outside
    // the finished width, and end 1/4" and 1-3/4" past it.
    val design =
      Examples.f.copy(finished = Examples.f.finished.copy(length = inch(24), width = inch(16)))
    val arrange = stages(design).of(StageKind.ARRANGE_AND_GLUE)
    assertTrue(
      "Glue the rows into a block 24\" long and 19-1/2\" wide, measured across the outermost " +
        "tips; the sides are trimmed later." in arrange.stepTexts,
      arrange.text(),
    )
    val trim = stages(design).of(StageKind.TRIM)
    assertTrue(
      "Trim both sides to make the board 16\" wide, taking 1-3/4\" from each side, measured " +
        "from the outermost tips." in trim.stepTexts,
      trim.text(),
    )
  }

  private val chevron by lazy { stages(Examples.e) }

  @Test
  fun chevronStagesFollowBothGenerations() {
    assertEquals(
      listOf(
        StageKind.MILL,
        StageKind.PREPARE,
        StageKind.GLUE_PANELS,
        StageKind.FLATTEN_PANELS,
        StageKind.CROSSCUT,
        StageKind.ARRANGE_AND_GLUE,
        StageKind.FLATTEN_BOARD,
        StageKind.RIP_ASSEMBLY,
        StageKind.ARRANGE_AND_GLUE,
        StageKind.FLATTEN_BOARD,
        StageKind.TRIM,
        StageKind.FINISH,
      ),
      chevron.map { it.kind },
    )
    assertEquals((1..12).toList(), chevron.map { it.number })
  }

  @Test
  fun chevronStaircaseShiftsEachRowByWholeStripePeriods() {
    val stair = chevron.first { it.kind == StageKind.ARRANGE_AND_GLUE }
    assertEquals("Glue up the staircase", stair.title)
    val steps = stair.stepTexts
    assertTrue(
      "Make each row from one slice of each sub-panel, side by side in order: 1A and 1B." in steps,
      stair.text(),
    )
    assertTrue(
      "Lay the 14 rows as a staircase: each row shifted 1\" (1.000\") across from the one before, " +
        "always the same way, so every stripe runs straight on from row to row. That is 1 stripe " +
        "period, and it sets the stripes at 45° to the staircase." in steps,
      stair.text(),
    )
    assertTrue("""Each row is 1" (1.000") deep and 20" (20.000") wide.""" in steps, stair.text())
    val diagram = assertNotNull(stair.diagram)
    // One box for each strip of each of the 14 rows.
    assertEquals(560, diagram.elements.count { it is DiagramElement.Box })
    // At 30° the row height is √3", shown to the 64th.
    val e2 = stages(Examples.e2).first { it.kind == StageKind.ARRANGE_AND_GLUE }
    assertTrue(
      """Each row is 1-47/64" (1.732") deep and 16-1/2" (16.500") wide.""" in e2.stepTexts,
      e2.text(),
    )
    assertTrue("sets the stripes at 30° to the staircase" in e2.text(), e2.text())
  }

  @Test
  fun chevronStaircaseIsFlattenedOnBothFacesBeforeRipping() {
    val flatten = chevron.filter { it.kind == StageKind.FLATTEN_BOARD }
    assertEquals("Flatten the staircase", flatten[0].title)
    assertTrue(
      "Flatten both faces of panel 2 (the staircase) to 1-5/8\" with the router sled, then sand " +
        "out the router marks, taking about 1/16\" off each face." in flatten[0].stepTexts,
      flatten[0].text(),
    )
    assertTrue(flatten[0].callouts.any { it.kind == CalloutKind.WARNING && "planer" in it.text })
    assertEquals("Flatten the board", flatten[1].title)
  }

  @Test
  fun chevronRipStageJointsThenRipsColumnsAlongTheStaircase() {
    val rip = chevron.of(StageKind.RIP_ASSEMBLY)
    assertEquals("Rip panel 2 into columns", rip.title)
    val text = rip.text()
    assertTrue("Wait until the glue has cured fully" in text, text)
    assertTrue(
      "Joint one stepped edge of panel 2 straight along the staircase, with a sled or a " +
        "straightedge jig, cutting just inside the corners of the steps." in rip.stepTexts,
      text,
    )
    assertTrue(
      """Set the rip fence 1-5/8" (1.625") from the blade, raise the blade just over 1-5/8", """ +
        "and rip column 1 off the jointed edge." in rip.stepTexts,
      text,
    )
    assertTrue(
      "Reset the fence to 1-1/2\" (1.500\") and rip columns 2 to 7." in rip.stepTexts,
      text,
    )
    assertTrue(
      "Set the fence to 1-5/8\" (1.625\") again and rip column 8, leaving the other stepped edge " +
        "as waste." in rip.stepTexts,
      text,
    )
    val lines = assertNotNull(rip.diagram).elements.filterIsInstance<DiagramElement.Line>()
    assertEquals(9, lines.count { it.dashed })
  }

  @Test
  fun chevronColumnsAreTurnedOverAndSlidSoTheStripesMeet() {
    val glue = chevron.filter { it.kind == StageKind.ARRANGE_AND_GLUE }[1]
    assertEquals("Arrange and glue the columns", glue.title)
    val text = glue.text()
    assertTrue(
      "Turn every other column (columns 2, 4, 6, …) over, top face down, so its stripes slope " +
        "the other way and meet its neighbours' in V's." in glue.stepTexts,
      text,
    )
    // Column 2 slides 3-1/2 − 2√2 = 0.6716"; the slides are in the table.
    assertTrue("Column 1 stays put." in text, text)
    val diagram = assertNotNull(glue.diagram)
    assertTrue(diagram.elements.any { it is DiagramElement.Polygon && it.hatched })
    assertTrue(diagram.elements.any { it is DiagramElement.Text && "turned over" in it.text })
    val e2 = stages(Examples.e2).filter { it.kind == StageKind.ARRANGE_AND_GLUE }[1]
    val slides = e2.steps.filterIsInstance<StageStep.Table>().single().rows
    assertEquals(listOf("2", "3/64\" (0.041\")"), slides.first())
  }

  @Test
  fun chevronTrimCutsBothRaggedEndsSquare() {
    val trim = chevron.of(StageKind.TRIM)
    val ends = trim.stepTexts.first()
    assertTrue(
      ends.startsWith("Cut both ends square to make the board 16\" long: the first cut "),
      ends,
    )
    assertTrue("from the tip of column 1, and the second 16\" beyond it." in ends, ends)
    assertTrue(
      "Trim both sides to make the board 12\" wide, taking 1/8\" from each side." in trim.stepTexts,
      trim.text(),
    )
  }
}
