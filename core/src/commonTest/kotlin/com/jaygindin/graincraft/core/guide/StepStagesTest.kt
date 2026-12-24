package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.Examples.inch
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.fabrication.cutListOf
import com.jaygindin.graincraft.core.fabrication.lumber
import com.jaygindin.graincraft.core.patterns.build
import com.jaygindin.graincraft.core.patterns.run
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StepStagesTest {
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

  private fun List<Stage>.of(kind: StageKind) = single { it.kind == kind }

  @Test
  fun bookmatchStagesInOrder() {
    val guide = stages(Examples.exampleH)
    assertEquals(
      listOf(
        "Buy and mill stock",
        "Prepare for glue-up",
        "Resaw the blank",
        "Plane the sawn faces",
        "Open the book and glue",
        "Flatten the board",
        "Trim to size",
        "Finish",
      ),
      guide.map { it.title },
    )
    assertEquals((1..guide.size).toList(), guide.map { it.number })

    val book = guide.of(StageKind.OPEN_THE_BOOK)
    assertEquals(
      listOf(
        "Open the halves like a book: turn the top half over about the edge that meets the " +
          "seam, so both sawn faces are up and the figure mirrors across the seam.",
        "Glue the two halves with the 1/4\" Hard Maple seam strip between them: half, seam, " +
          "half, 11-1/4\" wide.",
        "The arcs in the diagram show which way the growth rings curve on each end: lay the " +
          "seam strip heart side up, with the face that was toward the tree's pith on top.",
        "Clamp with even pressure until glue beads along every joint, and let it cure as the " +
          "glue's label says.",
      ),
      book.stepTexts,
    )
    val opened = checkNotNull(book.diagram).elements.filterIsInstance<DiagramElement.Box>()
    assertEquals(listOf(false, false, true), opened.map { it.hatched })

    assertEquals(
      listOf("""Flatten both faces of the board with the thickness planer, from 13/16" to 3/4"."""),
      guide.of(StageKind.FLATTEN_PANELS).stepTexts,
    )
    assertEquals(
      listOf(
        """Trim both ends to make the board 16" long, taking 1" from each end.""",
        """Trim both sides to make the board 11" wide, taking 1/8" from each side.""",
      ),
      guide.of(StageKind.TRIM).stepTexts,
    )
  }

  @Test
  fun bookmatchResawSetsTheFenceToTheSixtyFourth() {
    val guide = stages(Examples.exampleH)
    val resaw = guide.of(StageKind.RESAW)
    assertEquals(
      listOf(
        "Stand the Black Walnut blank on edge on the bandsaw, against a tall fence set " +
          """27/32" from the blade: half the blank's 1-3/4" less half the 1/16" kerf.""",
        "Resaw it down the middle of its thickness into two halves, each 27/32\" thick.",
        "Mark the two sawn faces, and keep the halves together the way they came off the saw: " +
          "the sawn faces become the board's top.",
      ),
      resaw.stepTexts,
    )
    val diagram = checkNotNull(resaw.diagram)
    val fence = diagram.elements.filterIsInstance<DiagramElement.Dimension>()
    assertTrue(fence.any { it.label == "27/32\"" }, "the fence distance: $fence")
    assertTrue(diagram.elements.any { it is DiagramElement.Line && it.dashed }, "the cut line")

    val plane = guide.of(StageKind.PLANE_SAWN_FACES)
    assertEquals(
      listOf(
        "Plane the sawn face of each half, sawn face up, taking 1/32\" off, until each half is " +
          "13/16\" thick.",
      ),
      plane.stepTexts,
    )
  }

  @Test
  fun bookmatchWithoutASeamGluesTheHalvesEdgeToEdge() {
    val guide = stages(Examples.exampleJ)
    val resaw = guide.of(StageKind.RESAW)
    assertTrue(
      resaw.stepTexts.first().contains("set 19/32\" from the blade"),
      resaw.stepTexts.first(),
    )
    assertEquals(
      "Glue the two halves edge to edge, 10-1/4\" wide.",
      guide.of(StageKind.OPEN_THE_BOOK).stepTexts[1],
    )
  }

  @Test
  fun halvesMadeAsTheirOwnSubPanelsHaveNothingToGlue() {
    val book =
      stages(Examples.exampleJ, ShopProfile(planerMaxWidth = inch(6))).of(StageKind.OPEN_THE_BOOK)
    assertEquals(
      listOf(
        "Open the halves like a book: turn the top half over about the edge that meets the seam, " +
          "so both sawn faces are up and the figure mirrors across the seam.",
        "The board is made as 2 sub-panels (1A and 1B), each narrow enough for the thickness " +
          "planer; they are joined after flattening.",
        "1A is the bottom half and 1B is the top half; each is a single piece, so there is " +
          "nothing to glue until they are joined.",
        "The arcs in the diagram show which way the growth rings curve on each end.",
      ),
      book.stepTexts,
    )
    assertEquals(1, book.callouts.size, book.callouts.toString())
  }

  @Test
  fun onlySubPanelsOfSeveralPiecesAreGlued() {
    val book =
      stages(Examples.exampleH, ShopProfile(planerMaxWidth = inch(6))).of(StageKind.OPEN_THE_BOOK)
    assertEquals(
      "Glue up 1B from the seam strip and the top half. 1A is the bottom half, a single piece.",
      book.stepTexts[2],
    )
    assertTrue(book.stepTexts.any { it.startsWith("Clamp") }, book.stepTexts.toString())
  }

  @Test
  fun wideBookmatchIsGluedAsSubPanels() {
    val guide = stages(Examples.exampleH, ShopProfile(planerMaxWidth = inch(6)))
    val book = guide.of(StageKind.OPEN_THE_BOOK)
    assertTrue(
      "The board is made as 2 sub-panels (1A and 1B), each narrow enough for the thickness " +
        "planer; they are joined after flattening." in book.stepTexts,
      book.stepTexts.toString(),
    )
    val flatten = guide.of(StageKind.FLATTEN_PANELS)
    assertEquals(
      listOf(
        "Flatten 1A and 1B with the thickness planer to 25/32\".",
        "Glue the sub-panels together edge to edge, in order.",
        "Level the joint to 3/4\" with a hand plane or sander.",
      ),
      flatten.stepTexts,
    )
  }

  /** Split boards are flattened 1/32" proud, which 1/16" precision would round up to the next. */
  @Test
  fun splitEdgeAndFaceGrainBoardsAreFlattenedToTheSixtyFourth() {
    val narrowPlaner = ShopProfile(planerMaxWidth = inch(6))
    for ((design, target) in listOf(Examples.b to "1-9/32\"", Examples.exampleG to "25/32\"")) {
      val flatten = stages(design, narrowPlaner).of(StageKind.FLATTEN_PANELS)
      assertTrue(
        flatten.stepTexts.first().endsWith("with the thickness planer to $target."),
        flatten.stepTexts.first(),
      )
    }
  }

  @Test
  fun flatteningAThicknessBetweenSixteenthsPrintsItInFull() {
    val g = Examples.exampleG
    val design = g.copy(finished = g.finished.copy(thickness = inch(0, 23, 32)))
    assertEquals(
      listOf(
        "Flatten both faces of the board with the thickness planer, from 25/32\" to 23/32\".",
      ),
      stages(design).of(StageKind.FLATTEN_PANELS).stepTexts,
    )
    assertEquals(
      "Level the joint to 23/32\" with a hand plane or sander.",
      stages(design, ShopProfile(planerMaxWidth = inch(6)))
        .of(StageKind.FLATTEN_PANELS)
        .stepTexts
        .last(),
    )
  }
}
