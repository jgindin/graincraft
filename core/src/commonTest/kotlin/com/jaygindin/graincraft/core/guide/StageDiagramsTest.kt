package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.fabrication.cutListOf
import com.jaygindin.graincraft.core.fabrication.lumber
import com.jaygindin.graincraft.core.patterns.build
import com.jaygindin.graincraft.core.patterns.run
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.WoodCatalog
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The species legend is data on the diagram, not shapes drawn into it. */
class StageDiagramsTest {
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

  private fun base(id: String) = assertNotNull(WoodCatalog.byId(id)).raw.base

  @Test
  fun glueDiagramLegendIsData() {
    val diagram =
      assertNotNull(stages(Examples.a).single { it.kind == StageKind.GLUE_PANELS }.diagram)
    assertEquals(
      listOf(
        LegendEntry(base("black-walnut"), "Black Walnut"),
        LegendEntry(base("hard-maple"), "Hard Maple"),
      ),
      diagram.legend,
    )
    val texts = diagram.elements.filterIsInstance<DiagramElement.Text>().map { it.text }
    assertTrue(texts.none { it == "Black Walnut" || it == "Hard Maple" }, texts.toString())
    val dimension = diagram.elements.filterIsInstance<DiagramElement.Dimension>().maxOf { it.y1 }
    assertEquals(dimension + MARGIN, diagram.height, 1e-9)
  }

  @Test
  fun bandDiagramLegendIsData() {
    val cubes = stages(Examples.d).single { it.kind == StageKind.GLUE_PANELS }
    val diagram = assertNotNull(cubes.diagram)
    assertTrue(diagram.legend.isNotEmpty())
    val texts = diagram.elements.filterIsInstance<DiagramElement.Text>().map { it.text }
    assertTrue(diagram.legend.none { it.name in texts }, texts.toString())
    val dimension = diagram.elements.filterIsInstance<DiagramElement.Dimension>().maxOf { it.y1 }
    assertEquals(dimension + MARGIN, diagram.height, 1e-9)
  }
}
