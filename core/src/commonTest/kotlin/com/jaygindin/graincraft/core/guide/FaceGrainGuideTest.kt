package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.Examples.inch
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.fabrication.cutListOf
import com.jaygindin.graincraft.core.fabrication.lumber
import com.jaygindin.graincraft.core.patterns.build
import com.jaygindin.graincraft.core.patterns.run
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun Diagram.arcs() = elements.filterIsInstance<DiagramElement.Arc>()

private fun Diagram.boards() = elements.filterIsInstance<DiagramElement.Box>()

/** Whether the arc bows up, as rings round a pith below the board do. */
private fun DiagramElement.Arc.bowsUp() = curve().control.second < curve().start.second

private fun boards(vararg widths: Int) =
  Examples.exampleG.copy(
    pattern =
      PatternSpec.Stripes(
        widths.mapIndexed { i, w ->
          Strip(if (i % 2 == 0) "black-walnut" else "hard-maple", inch(w))
        },
      ),
  )

class FaceGrainGuideTest {
  private fun stages(design: BoardDesign, profile: ShopProfile = ShopProfile()): List<Stage> {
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

  private fun text(stages: List<Stage>) =
    stages.joinToString("\n") { s ->
      (listOf(s.title) + s.steps.map { it.plainText() } + s.callouts.map { it.text }).joinToString(
        "\n",
      )
    }

  private fun glueStage(design: BoardDesign, profile: ShopProfile = ShopProfile()) =
    stages(design, profile).single { it.kind == StageKind.GLUE_PANELS }

  private fun ringSteps(stage: Stage) =
    stage.steps.map { it.plainText() }.filter { "heart side" in it }

  private fun ringStep(sides: String) =
    "Lay the boards side by side with the rings on their end grain alternating: heart side (the " +
      "face that was toward the tree's pith) $sides from the left, as the arcs in the diagram " +
      "show, so their cupping tends to cancel."

  @Test
  fun stripesGlueUpSaysRingsAlternate() {
    assertEquals(
      listOf(ringStep("down, up, down")),
      ringSteps(glueStage(Examples.exampleG)),
    )
  }

  @Test
  fun ringStepNamesTheSidesOfTheBoardsThereAre() {
    assertEquals(listOf(ringStep("down, up")), ringSteps(glueStage(boards(5, 6))))
    assertEquals(
      listOf(ringStep("down, up, down and so on")),
      ringSteps(glueStage(boards(3, 3, 3, 2))),
    )
    assertEquals(emptyList(), ringSteps(glueStage(boards(11))))
  }

  @Test
  fun splitPanelsSayItOnceAndKeepAlternating() {
    val glue = glueStage(Examples.exampleG, ShopProfile(planerMaxWidth = inch(9)))
    assertTrue(glue.steps.any { "sub-panels" in it.plainText() }, "the panel is split")
    assertEquals(listOf(ringStep("down, up, down")), ringSteps(glue))
    assertEquals(listOf(false, true, false), checkNotNull(glue.diagram).arcs().map { it.heartUp })
  }

  @Test
  fun diagramHasOneArcPerBoardMatchingHeartSide() {
    val diagram = checkNotNull(glueStage(Examples.exampleG).diagram)
    val arcs = diagram.arcs()
    assertEquals(listOf(false, true, false), arcs.map { it.heartUp })
    assertEquals(listOf(true, false, true), arcs.map { it.bowsUp() })
    // Each arc is on its own board's end, in that board's wood.
    assertEquals(
      diagram.boards().map { listOf(it.x, it.y, it.w, it.h, it.fill) },
      arcs.map { listOf(it.x, it.y, it.w, it.h, it.fill) },
    )
  }

  @Test
  fun bookmatchDiagramShowsMirroredArcs() {
    val book = stages(Examples.exampleH).single { it.kind == StageKind.OPEN_THE_BOOK }
    val arcs = checkNotNull(book.diagram).arcs()
    // The bottom half lies as sawn, the seam strip is the second board and the top half is turned.
    assertEquals(listOf(false, true, true), arcs.map { it.heartUp })
    val bottom = arcs.first().curve()
    val top = arcs.last().curve()
    val middle = arcs.first().y + arcs.first().h / 2
    assertEquals(bottom.start.second - middle, middle - top.start.second, 1e-9)
    assertEquals(bottom.control.second - middle, middle - top.control.second, 1e-9)

    val unseamed = stages(Examples.exampleJ).single { it.kind == StageKind.OPEN_THE_BOOK }
    assertEquals(listOf(false, true), checkNotNull(unseamed.diagram).arcs().map { it.heartUp })
  }

  @Test
  fun bookStageSaysWhatTheArcsShow() {
    fun arcSteps(design: BoardDesign) =
      stages(design)
        .single { it.kind == StageKind.OPEN_THE_BOOK }
        .steps
        .map { it.plainText() }
        .filter { "arcs" in it }
    val arcs = "The arcs in the diagram show which way the growth rings curve on each end"
    assertEquals(
      listOf(
        "$arcs: lay the seam strip heart side up, with the face that was toward the tree's pith " +
          "on top.",
      ),
      arcSteps(Examples.exampleH),
    )
    assertEquals(listOf("$arcs."), arcSteps(Examples.exampleJ))
  }

  @Test
  fun edgeAndEndGrainGuidesUnchanged() {
    val examples = listOf(Examples.a, Examples.b, Examples.c, Examples.d, Examples.e, Examples.f)
    // Fingerprints of each example's stage titles, steps and callouts.
    assertEquals(
      listOf(-1046871918, 397975655, -2022599487, 1774177681, 847195238, -312642604),
      examples.map { text(stages(it)).hashCode() },
    )
    assertTrue(examples.all { d -> stages(d).all { it.diagram?.arcs().orEmpty().isEmpty() } })
  }
}
