package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.Examples.inch
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.PlanExamples.surfaced
import com.gindin.graincraft.core.stock.PlanSection
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.compiled
import com.gindin.graincraft.core.stock.fromPieces
import com.gindin.graincraft.core.stock.partsOf
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.stripLetters
import com.gindin.graincraft.core.stock.stripsOf
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The milling stage once the owner's lumber gives some of the parts. */
class LumberGuideTest {
  private val profile = ShopProfile()
  private val fmt = Examples.fmt
  private val woods = Woods(emptyList())

  private fun CompiledDesign.plan(vararg pieces: StockPiece): LumberPlan =
    planLumber(stripsOf(cutList), pieces.toList(), profile)

  private fun CompiledDesign.from(vararg pieces: StockPiece): CompiledDesign =
    withLumber(plan(*pieces), woods, profile, fmt)

  private fun CompiledDesign.milling(): StageStep =
    stages.single { it.kind == StageKind.MILL }.steps.single()

  private fun CompiledDesign.rows(): List<List<String>> = (milling() as StageStep.Table).rows

  private fun strip(id: Int, width: Length, height: Length, woodId: String = "hard-maple") =
    StripNeed(id, woodId, width, height, inch(18), PartOrientation.EDGE_ON, listOf("1"))

  /** Example A's compile with other parts to mill, for sizes no small design gives. */
  private fun milling(vararg strips: StripNeed): CompiledDesign =
    compiled(Examples.a).copy(cutList = partsOf(strips.toList(), profile))

  private fun maple(thickness: Length) =
    PlanExamples.piece(
      "map1",
      PieceLabel("MAP", listOf(1)),
      "hard-maple",
      surfaced(thickness, inch(6), inch(24)),
    )

  @Test
  fun exampleWNamesThePieceOfEachWalnutStripAndBuysTheMaple() {
    val a = compiled(Examples.a)
    val walnut =
      listOf(
        listOf(
          "1",
          "Black Walnut",
          """1-5/8" × 1-9/16" × 23"""",
          "panel 1A",
          """Cut strip A from WAL 9, by its steps under "From your lumber".""",
        ),
        listOf(
          "3",
          "Black Walnut",
          """1-1/2" × 1-9/16" × 23"""",
          "panels 1A, 1B",
          """Cut strips E, F and G from WAL 14, by its steps under "From your lumber".""",
        ),
      )
    val rows = a.from(PlanExamples.wal14, PlanExamples.wal9).rows()
    assertEquals(walnut, rows.filter { it[1] == "Black Walnut" })
    val maple = a.rows().filter { it[1] == "Hard Maple" }
    assertEquals(maple, rows.filter { it[1] == "Hard Maple" })
    assertTrue(maple.all { it.last().startsWith("Plane 8/4 stock to ") }, "$maple")
    assertEquals(a.rows().map { it.take(4) }, rows.map { it.take(4) })
  }

  /** One cut of `WAL 14` is made, and the strip it spoiled is to come from what is left of it. */
  @Test
  fun aCutThatIsDoneIsNotAskedForAgain() {
    val a = compiled(Examples.a)
    val plan = a.plan(PlanExamples.wal14, PlanExamples.wal9)
    val fourteen = plan.pieces.single { it.piece.id == "wal14" }
    val spoiled = fourteen.gives.last()
    val again = PlanSection(inch(23), listOf(spoiled))
    val both =
      plan.copy(
        pieces =
          plan.pieces.filter { it !== fourteen } +
            fourteen.copy(cut = true, strips = plan.strips, notHeld = setOf(spoiled.stripId)) +
            fourteen.copy(sections = listOf(again)),
      )
    val rows = a.withLumber(both, woods, profile, fmt).rows().filter { it[1] == "Black Walnut" }
    assertEquals(
      listOf(
        "1" to """Cut strip A from WAL 9, by its steps under "From your lumber".""",
        "2" to "Strips E and F are already cut, from WAL 14.",
        "1" to """Cut strip G from WAL 14, by its steps under "From your lumber".""",
      ),
      rows.map { it.first() to it.last() },
    )
    val cells = both.fromPieces(a.cutList).map { it.labels }.filter { it.isNotEmpty() }
    assertEquals(listOf(listOf("WAL 9"), listOf("WAL 14 (cut)", "WAL 14")), cells)
  }

  @Test
  fun theOnlyPartWhenItIsCutIsASentenceWithNothingToDo() {
    val one = milling(strip(0, inch(0, 3, 4), inch(1)), strip(1, inch(0, 3, 4), inch(1)))
    val plan = one.plan(maple(inch(1)))
    val cut = plan.copy(pieces = plan.pieces.map { it.copy(cut = true, strips = plan.strips) })
    assertEquals(
      StageStep.Text(
        """2 Hard Maple parts 3/4" × 1" × 18" (panel 1): strips A and B are already cut, """ +
          "from MAP 1.",
      ),
      one.withLumber(cut, woods, profile, fmt).milling(),
    )
    val single =
      one.withLumber(
        cut.copy(pieces = cut.pieces.map { it.copy(notHeld = setOf(0)) }),
        woods,
        profile,
        fmt,
      )
    val how = (single.milling() as StageStep.Table).rows.map { it.last() }
    assertEquals("Strip B is already cut, from MAP 1.", how.first())
  }

  @Test
  fun exampleVNamesEachStripOnce() {
    val rows = compiled(Examples.a).from(PlanExamples.wal14).rows()
    assertEquals(
      listOf(
        "1" to """Cut strip A from WAL 14, by its steps under "From your lumber".""",
        "3" to """Cut strips E, F and G from WAL 14, by its steps under "From your lumber".""",
      ),
      rows.filter { it[1] == "Black Walnut" }.map { it.first() to it.last() },
    )
  }

  /** Its strips' ids are not their places, and `WAL 14` is in the plan twice. */
  @Test
  fun aBoardPlannedAgainNamesEachStripByTheLetterItWasCutWith() {
    val plan = PlanExamples.cutAndPlannedAgain()
    val rows = compiled(Examples.a).withLumber(plan, woods, profile, fmt).rows()
    val added = stripLetters(plan.strips.maxOf { it.id })
    assertEquals(
      listOf(
        "1" to """Cut strip $added from WAL 14, by its steps under "From your lumber".""",
        "2" to "Strips F and G are already cut, from WAL 14.",
        "1" to """Cut strip E from WAL 14, by its steps under "From your lumber".""",
      ),
      rows.filter { it[1] == "Black Walnut" }.map { it.first() to it.last() },
    )
  }

  @Test
  fun aSpoiledStripIsMilledFromThePieceThatGivesItNow() {
    val a = compiled(Examples.a)
    val plan = a.plan(PlanExamples.wal14, PlanExamples.wal9)
    val spoiled = a.withLumber(PlanExamples.spoiledFirst(plan), woods, profile, fmt)
    assertEquals(a.withLumber(plan, woods, profile, fmt).rows(), spoiled.rows())
  }

  @Test
  fun exampleXNamesTheThickerPieceAndNotTheCutListsStock() {
    val design =
      milling(
        strip(0, inch(0, 3, 4), inch(1, 5, 16)),
        strip(1, inch(0, 3, 4), inch(1, 5, 16)),
        strip(2, inch(1, 3, 4), inch(1, 5, 16), "black-walnut"),
      )
    val row = design.from(PlanExamples.map3).rows().first()
    assertEquals("2", row.first())
    assertEquals(
      """Cut strips A and B from MAP 3, by its steps under "From your lumber".""",
      row.last(),
    )
    assertFalse("4/4 stock" in design.from(PlanExamples.map3).milling().plainText())
  }

  @Test
  fun theOnlyPartWhollyFromOnePieceIsASentence() {
    val strips = Array(2) { strip(it, inch(0, 3, 4), inch(1, 5, 16)) }
    assertEquals(
      StageStep.Text(
        """Mill 2 Hard Maple parts 3/4" × 1-5/16" × 18" (panel 1): cut strips A and B """ +
          """from MAP 3, by its steps under "From your lumber".""",
      ),
      milling(*strips).from(PlanExamples.map3).milling(),
    )
  }

  /** One of the two is to buy, so the part has two rows, the owner's first. */
  @Test
  fun theOnlyPartFromAPieceAndTheYardIsATable() {
    val strips = Array(2) { strip(it, inch(0, 3, 4), inch(4)) }
    assertEquals(
      listOf(
        "1" to """Cut strip A from MAP 1, by its steps under "From your lumber".""",
        "1" to "Plane 4/4 stock to 3/4\", then rip to 4\".",
      ),
      milling(*strips).from(maple(inch(0, 3, 4))).rows().map { it.first() to it.last() },
    )
  }

  @Test
  fun laminatedPartsAreStillGluedInPairs() {
    val strips = List(2) { strip(it, inch(0, 3, 4), inch(1)).copy(laminated = true) }
    val other = strip(2, inch(0, 3, 4), inch(2))
    val rows = milling(*(strips + other).toTypedArray()).from(maple(inch(1))).rows()
    assertEquals(
      listOf(
        """Cut strips A and B from MAP 1, by its steps under "From your lumber". Face-glue in """ +
          "pairs.",
        """Cut strip C from MAP 1, by its steps under "From your lumber".""",
      ),
      rows.map { it.last() },
    )
  }

  /** A design opened on another machine, whose list lacks the wood. */
  @Test
  fun aWoodTheDesignCarriesIsNamed() {
    val wood =
      checkNotNull(woods.byId("hard-maple")).copy(id = "custom-1", name = "Elm", custom = true)
    val b = milling(strip(0, inch(0, 3, 4), inch(1), "custom-1"), strip(1, inch(1), inch(2)))
    val design = b.copy(design = b.design.copy(embeddedCustomWoods = listOf(wood)))

    val rows = design.from(maple(inch(1))).rows()

    assertEquals(listOf("Elm", "Hard Maple"), rows.map { it[1] })
  }

  @Test
  fun aPlanWithNoPiecesKeepsTheSameDesign() {
    val a = compiled(Examples.a)
    assertSame(a, a.from())
    assertSame(a, a.from(PlanExamples.wal20))
  }

  @Test
  fun onlyTheMillingStepsChange() {
    val a = compiled(Examples.a)
    val planned = a.from(PlanExamples.wal14)
    assertEquals(a, planned.copy(stages = a.stages))
    assertEquals(
      a.stages,
      planned.stages.map { s ->
        if (s.kind == StageKind.MILL) s.copy(steps = listOf(a.milling())) else s
      },
    )
  }

  /** What the rows say of a part: its wood, its size and its panels. */
  private fun List<List<String>>.countsPerPart(): Map<List<String>, Int> = groupBy {
    it.subList(1, 4)
  }
    .mapValues { (_, rows) -> rows.sumOf { it.first().toInt() } }

  /** The strips each piece gives, as the milling stage names them. */
  private fun StageStep.lettersByPiece(): List<Pair<String, String>> =
    Regex("ut strips? ([A-Z, and]+) from (WAL \\d+), by").findAll(plainText()).toList().flatMap {
      row ->
      val (letters, piece) = row.destructured
      letters.split(", ", " and ").map { piece to it }
    }

  /** Every pattern on [PlanExamples.randomPieces], which give some of each and not all. */
  @Test
  fun theRowsNameTheStripsOfThePiecesDiagramsAndTheCountsAddUp() {
    for (design in PlanExamples.buildable) {
      val compiled = compiled(design)
      val pieces = PlanExamples.randomPieces(compiled.cutList.map { it.speciesId }.distinct())
      val plan = compiled.plan(*pieces.toTypedArray())
      val planned = compiled.withLumber(plan, woods, profile, fmt).milling()
      val drawn =
        plan.pieces.flatMap { piece ->
          cuttingDiagram(piece, plan.strips, woods, profile, fmt).stripLabels().map {
            "${piece.piece.label}" to it
          }
        }
      assertEquals(drawn.sortedBy { "$it" }, planned.lettersByPiece().sortedBy { "$it" }, "$design")
      val before = compiled.milling()
      if (before is StageStep.Table) {
        val rows = (planned as StageStep.Table).rows
        assertEquals(before.rows.countsPerPart(), rows.countsPerPart(), "$design")
        for (row in rows.filter { "from WAL" in it.last() }) {
          val named = row.last().substringBefore(" from ").split(", ", " and ").size
          assertEquals(row.first().toInt(), named, "$row")
        }
      } else {
        val count =
          if (planned is StageStep.Table) planned.rows.sumOf { it.first().toInt() }
          else planned.plainText().removePrefix("Mill ").substringBefore(" ").toInt()
        assertEquals(compiled.cutList.sumOf { it.count }, count, "$design")
      }
    }
  }

  /** Not the piece's name, which is on the hatched end left over. */
  private fun Diagram.stripLabels(): List<String> = elements.mapNotNull {
    when (it) {
      is DiagramElement.Box -> it.label.takeUnless { _ -> it.hatched }
      is DiagramElement.Polygon -> it.label.takeUnless { _ -> it.hatched }
      else -> null
    }
  }

  /** The mortar panel is M, so no strip may be. */
  @Test
  fun noStripOfABrickBoardIsCalledAsAPanelIs() {
    val bricks =
      PatternSpec.Brick("american-cherry", "hard-maple", inch(1), inch(1, 1, 2), inch(0, 1, 4))
    val small = Dimensions(inch(12), inch(9), inch(1, 1, 2))
    val brick = compiled(Examples.c.copy(finished = small, pattern = bricks))
    val strips = stripsOf(brick.cutList)
    assertTrue("M" in brick.cutList.flatMap { it.panelNames } && strips.size > 12, "$strips")
    val letters = strips.map { stripLetters(it.id) }
    assertEquals(emptySet(), letters intersect brick.cutList.flatMap { it.panelNames }.toSet())
  }
}
