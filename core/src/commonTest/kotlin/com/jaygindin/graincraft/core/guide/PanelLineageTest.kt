package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.Examples.inch
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.fabrication.cutListOf
import com.jaygindin.graincraft.core.fabrication.lumber
import com.jaygindin.graincraft.core.patterns.build
import com.jaygindin.graincraft.core.patterns.run
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Builds with generations name the panel each stage cuts, flattens or glues, and what it uses up.
 */
class PanelLineageTest {
  private fun stages(design: BoardDesign): List<Stage> {
    val profile = ShopProfile()
    val result = build(design.grainMode, design.finished, design.pattern, profile)
    val parts = cutListOf(result.recipe, profile)
    return planStages(
      design,
      run(result),
      parts,
      lumber(parts, profile),
      Woods(emptyList()),
      profile,
      Examples.fmt,
    )
  }

  private fun List<Stage>.of(kind: StageKind): Stage = single { it.kind == kind }

  private fun Stage.text(): String = stepTexts.joinToString("\n")

  @Test
  fun basketweaveRipSaysTheSubPanelsAreUsedUp() {
    val rip = stages(Examples.f).of(StageKind.RIP_ASSEMBLY)
    assertEquals(
      "This uses up sub-panels 1A and 1B: their sticks are glued into panel 2 next.",
      rip.stepTexts.last(),
    )
  }

  @Test
  fun basketweaveStickGlueUpSaysWhatPanelTwoIsMadeOf() {
    val glue = stages(Examples.f).filter { it.kind == StageKind.GLUE_PANELS }[1]
    assertEquals("Panel 2 is glued from the 10 sticks of panel 1.", glue.stepTexts.first())
  }

  @Test
  fun basketweaveCrosscutNamesPanelTwoAndItsSubPanels() {
    val cut = stages(Examples.f).of(StageKind.CROSSCUT)
    assertEquals("Crosscut panel 2 into slices", cut.title)
    assertEquals(
      "Square one end of sub-panels 2A and 2B first, taking off as little as you can.",
      cut.stepTexts.first(),
    )
  }

  @Test
  fun basketweaveRipIsTitledForPanelOneAndKeepsSticksByPanel() {
    val rip = stages(Examples.f).of(StageKind.RIP_ASSEMBLY)
    assertEquals("Rip panel 1 into sticks", rip.title)
    assertTrue(
      "Keep the sticks of sub-panels 1A and 1B in the order they come off the saw, each " +
        "panel's apart from the others, and mark their top faces." in rip.stepTexts,
      rip.text(),
    )
  }

  @Test
  fun crosscutKeepsTheNamedPanelsSlicesApart() {
    val cut = stages(Examples.f).of(StageKind.CROSSCUT)
    assertTrue(
      "Keep the slices of sub-panels 2A and 2B stacked in cutting order, each panel's in its " +
        "own stack." in cut.stepTexts,
      cut.text(),
    )
    assertEquals(
      "Keep each panel's slices stacked in cutting order.",
      stages(Examples.a).of(StageKind.CROSSCUT).stepTexts.last(),
    )
  }

  @Test
  fun basketweaveFlattenNamesTheSubPanels() {
    val flatten = stages(Examples.f).of(StageKind.FLATTEN_PANELS)
    assertTrue(
      flatten.stepTexts.first().startsWith("Flatten sub-panels 1A and 1B with"),
      flatten.text(),
    )
  }

  @Test
  fun chevronNamesPanelOneAndTheStaircase() {
    val stages = stages(Examples.e)
    assertEquals("Crosscut panel 1 into slices", stages.of(StageKind.CROSSCUT).title)
    val stair = stages.first { it.kind == StageKind.ARRANGE_AND_GLUE }
    assertEquals("This uses up panel 1's slices.", stair.stepTexts.last())
    assertEquals(
      "Panel 2 is glued from the slices of panel 1.",
      stair.stepTexts.first(),
    )
    assertEquals("Rip panel 2 into columns", stages.of(StageKind.RIP_ASSEMBLY).title)
    val rip = stages.of(StageKind.RIP_ASSEMBLY)
    assertEquals(
      "This uses up panel 2, the staircase: its columns are glued along the board next.",
      rip.stepTexts.last(),
    )
    val flatten = stages.first { it.title == "Flatten the staircase" }
    assertTrue("panel 2 (the staircase)" in flatten.text(), flatten.text())
  }

  @Test
  fun buildsWithoutGenerationsKeepTheirWording() {
    for (design in listOf(Examples.a, Examples.c)) {
      val cut = stages(design).of(StageKind.CROSSCUT)
      assertEquals("Crosscut the slices", cut.title)
      assertEquals(
        "Square one end of each panel first, taking off as little as you can.",
        cut.stepTexts.first(),
      )
    }
  }

  /** Small enough that no panel is split into sub-panels. */
  private fun small(design: BoardDesign, length: Int, width: Int) =
    design.copy(finished = Dimensions(inch(length), inch(width), design.finished.thickness))

  @Test
  fun anUnsplitBasketweaveKeepsOnePanelsPiecesWithoutNamingOthers() {
    val stages = stages(small(Examples.f, 9, 9))
    assertTrue(
      "Keep the sticks of panel 1 in the order they come off the saw, and mark their top " +
        "faces." in stages.of(StageKind.RIP_ASSEMBLY).stepTexts,
      stages.of(StageKind.RIP_ASSEMBLY).text(),
    )
    assertEquals(
      "Keep the slices of panel 2 stacked in cutting order.",
      stages.of(StageKind.CROSSCUT).stepTexts.last(),
    )
  }

  @Test
  fun anUnsplitChevronKeepsOnePanelsSlicesInOneStack() {
    val cut = stages(small(Examples.e, 10, 6)).of(StageKind.CROSSCUT)
    assertEquals("Keep the slices of panel 1 stacked in cutting order.", cut.stepTexts.last())
  }

  @Test
  fun flattenTitlesNameThePanelInBuildsWithGenerations() {
    assertEquals("Flatten panel 1", stages(Examples.f).of(StageKind.FLATTEN_PANELS).title)
    assertEquals(
      "Flatten panel 1",
      stages(Examples.e).first { it.kind == StageKind.FLATTEN_PANELS }.title,
    )
    assertEquals("Flatten the panels", stages(Examples.a).of(StageKind.FLATTEN_PANELS).title)
  }
}
