package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.Examples.inch
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.PlanExamples.surfaced
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.compiled
import com.gindin.graincraft.core.stock.partsOf
import com.gindin.graincraft.core.stock.planLumber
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

  private fun maple(thickness: Length, width: Length = inch(6), length: Length = inch(24)) =
    PlanExamples.piece(
      "map1",
      PieceLabel("MAP", listOf(1)),
      "hard-maple",
      surfaced(thickness, width, length),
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
          """Crosscut 23" from WAL 9, plane to 1-5/8", then rip to 1-9/16".""",
        ),
        listOf(
          "3",
          "Black Walnut",
          """1-1/2" × 1-9/16" × 23"""",
          "panels 1A, 1B",
          """Crosscut 23" from WAL 14, plane to 1-9/16", then rip to 1-1/2".""",
        ),
      )
    val rows = a.from(PlanExamples.wal14, PlanExamples.wal9).rows()
    assertEquals(walnut, rows.filter { it[1] == "Black Walnut" })
    val maple = a.rows().filter { it[1] == "Hard Maple" }
    assertEquals(maple, rows.filter { it[1] == "Hard Maple" })
    assertTrue(maple.all { it.last().startsWith("Plane 8/4 stock to ") }, "$maple")
    assertEquals(a.rows().map { it.take(4) }, rows.map { it.take(4) })
  }

  /** Two of the narrow strips share the wide one's section, and the third has its own. */
  @Test
  fun exampleVPlanesAgainWhatASectionLeavesTooThick() {
    val rows = compiled(Examples.a).from(PlanExamples.wal14).rows()
    assertEquals(
      listOf(
        """1""" to """Crosscut 23" from WAL 14, plane to 1-5/8", then rip to 1-9/16".""",
        "2" to
          """Crosscut 23" from WAL 14, plane to 1-5/8", then rip to 1-1/2". Then plane """ +
            "to 1-9/16\".",
        """1""" to """Crosscut 23" from WAL 14, plane to 1-9/16", then rip to 1-1/2".""",
      ),
      rows.filter { it[1] == "Black Walnut" }.map { it.first() to it.last() },
    )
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
    assertEquals("""Crosscut 18" from MAP 3, plane to 3/4", then rip to 1-5/16".""", row.last())
    assertFalse("4/4 stock" in design.from(PlanExamples.map3).milling().plainText())
  }

  @Test
  fun theOnlyPartWhollyFromOnePieceIsASentence() {
    val strips = Array(2) { strip(it, inch(0, 3, 4), inch(1, 5, 16)) }
    assertEquals(
      StageStep.Text(
        """Mill 2 Hard Maple parts 3/4" × 1-5/16" × 18" (panel 1): crosscut 18" from MAP 3, """ +
          "plane to 3/4\", then rip to 1-5/16\".",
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
        "1" to "Crosscut 18\" from MAP 1, then rip to 4\".",
        "1" to "Plane 4/4 stock to 3/4\", then rip to 4\".",
      ),
      milling(*strips).from(maple(inch(0, 3, 4))).rows().map { it.first() to it.last() },
    )
  }

  @Test
  fun aPieceAlreadyToThicknessIsOnlyRippedAsItsOwnStepsSay() {
    val piece = maple(inch(0, 3, 4))
    val design = milling(strip(0, inch(0, 3, 4), inch(1, 17, 64)))
    val plan = design.plan(piece)
    assertEquals(
      StageStep.Text(
        """Mill 1 Hard Maple part 3/4" × 1-17/64" × 18" (panel 1): crosscut 18" from MAP 1, """ +
          "then rip to 1-17/64\".",
      ),
      design.withLumber(plan, woods, profile, fmt).milling(),
    )
    assertFalse(cuttingSteps(plan.pieces.single(), plan.strips, profile, fmt).any { "lane" in it })
  }

  private fun hows(piece: StockPiece, vararg strips: StripNeed): List<Pair<String, String>> =
    milling(*strips).from(piece).rows().map { it.first() to it.last() }

  /** Too narrow for two strips side by side, so each of the two has a section. */
  private val narrow = inch(2)
  private val two = Array(2) { strip(it, inch(0, 3, 4), inch(1, 5, 16)) }
  private val other = strip(2, inch(0, 3, 4), inch(1), "black-walnut")

  @Test
  fun equalSectionsAreCrosscutInOneRow() {
    assertEquals(
      """2""" to """Crosscut 2 lengths of 18" from MAP 1, plane to 3/4", then rip to 1-5/16".""",
      hows(maple(inch(1), narrow, inch(40)), *two, other).first(),
    )
  }

  /** With the kerf, the first section leaves exactly the second. */
  @Test
  fun theSectionThatTakesTheRestOfThePieceIsNotCrosscut() {
    val length = inch(36) + profile.kerf
    assertEquals(
      listOf(
        """1""" to """Crosscut 18" from MAP 1, plane to 3/4", then rip to 1-5/16".""",
        "1" to "Plane MAP 1 to 3/4\", then rip to 1-5/16\".",
      ),
      hows(maple(inch(1), narrow, length), *two, other).dropLast(1),
    )
  }

  @Test
  fun aPieceAsLongAndThickAsItsStripsIsOnlyRipped() {
    assertEquals(
      "2" to "Rip MAP 1 to 1-5/16\".",
      hows(maple(inch(0, 3, 4), length = inch(18)), *two, other).first(),
    )
  }

  @Test
  fun sectionsOfDifferentLengthsAreRowsOfTheirOwn() {
    val long = two[1].copy(length = inch(20))
    assertEquals(
      listOf(
        """1""" to """Crosscut 18" from MAP 1, plane to 3/4", then rip to 1-5/16".""",
        """1""" to """Crosscut 20" from MAP 1, plane to 3/4", then rip to 1-5/16".""",
      ),
      hows(maple(inch(1), narrow, inch(40)), two[0], long),
    )
  }

  /** A short strip shares the long one's section, so it is crosscut as long as that. */
  @Test
  fun aStripShorterThanItsSectionIsCrosscutAtTheSectionsLength() {
    val long = two[1].copy(length = inch(20))
    assertEquals(
      listOf(20, 20).map {
        """1""" to """Crosscut $it" from MAP 1, plane to 3/4", then rip to 1-5/16"."""
      },
      hows(maple(inch(1)), two[0], long),
    )
  }

  /** The lengths to crosscut and the thicknesses to plane to first. */
  private fun List<String>.asks(crosscut: String, plane: String): Pair<Set<String>, Set<String>> {
    fun all(regex: String) = mapNotNull {
      Regex(regex).find(it)?.groupValues?.get(1)?.trimEnd('.', ',')
    }
      .toSet()
    return all(crosscut) to all(plane)
  }

  @Test
  fun theRowsAskForTheCrosscutsAndPlaningOfThePiecesOwnSteps() {
    for (design in PlanExamples.buildable) {
      val compiled = compiled(design)
      val longest = compiled.cutList.maxOf { it.length }
      val thickest = compiled.cutList.maxOf { it.fromThickness }
      val pieces =
        compiled.cutList.map(CutPart::speciesId).distinct().flatMapIndexed { i, wood ->
          listOf(longest, longest * 2 + profile.kerf, longest * 3).mapIndexed { n, length ->
            val size = surfaced(thickest, inch(4), length)
            PlanExamples.piece("$i-$n", PieceLabel("P", listOf(i * 3 + n)), wood, size)
          }
        }
      val plan = compiled.plan(*pieces.toTypedArray())
      val milling = compiled.withLumber(plan, woods, profile, fmt).milling()
      val rows =
        (milling as? StageStep.Table)?.rows?.map { it.last() } ?: listOf(milling.plainText())
      for (planned in plan.pieces) {
        val label = planned.piece.label
        val own = rows.filter { Regex("$label\\b") in it }
        assertEquals(
          cuttingSteps(planned, plan.strips, profile, fmt)
            .asks("Crosscut (\\S+) from", "(?:^|: )Plane to (\\S+)"),
          own.asks("rosscut (?:\\d+ lengths of )?(\\S+) from", "lane (?:$label )?to (\\S+), then"),
          "$label of $design",
        )
      }
    }
  }

  @Test
  fun aBevelledBlankKeepsItsTrueSizes() {
    val cubes =
      PlanExamples.buildable.map(::compiled).first { d ->
        d.cutList.any { it.bevel != null }
      }
    val part = cubes.cutList.first { it.bevel != null }
    val piece =
      PlanExamples.piece(
        "p",
        PieceLabel("WAL", listOf(1)),
        part.speciesId,
        surfaced(inch(4), inch(24), inch(200)),
      )
    val how = cubes.from(piece).rows().first { "WAL 1" in it.last() }.last()
    assertEquals(
      "Crosscut ${fmt.format(part.length)} from WAL 1, plane to " +
        "${fmt.formatPrecise(part.fromThickness)}, then rip to " +
        "${fmt.formatPrecise(part.ripWidth)}.",
      how,
    )
  }

  @Test
  fun laminatedPartsAreStillGluedInPairs() {
    val strips = List(2) { strip(it, inch(0, 3, 4), inch(1)).copy(laminated = true) }
    val other = strip(2, inch(0, 3, 4), inch(2))
    val rows = milling(*(strips + other).toTypedArray()).from(maple(inch(1))).rows()
    assertEquals(
      listOf(
        """Crosscut 18" from MAP 1, plane to 3/4", then rip to 1". Face-glue in pairs.""",
        """Crosscut 18" from MAP 1, plane to 3/4", then rip to 2".""",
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

  @Test
  fun theCountsOfEveryPartAddUpForEveryExample() {
    for (design in PlanExamples.buildable) {
      val compiled = compiled(design)
      // Short of the lumber for it all, so that rows are split.
      val pieces =
        compiled.cutList.map(CutPart::speciesId).distinct().flatMapIndexed { i, wood ->
          listOf(
            PlanExamples.piece("a$i", PieceLabel("A", listOf(i)), wood, PlanExamples.wal14.size),
            PlanExamples.piece("b$i", PieceLabel("B", listOf(i)), wood, PlanExamples.wal9.size),
          )
        }
      val planned = compiled.from(*pieces.toTypedArray())
      val before = compiled.milling()
      if (before is StageStep.Table) {
        assertEquals(before.rows.countsPerPart(), planned.rows().countsPerPart(), "$design")
      } else {
        val rows = planned.milling()
        val count =
          if (rows is StageStep.Table) rows.rows.sumOf { it.first().toInt() }
          else rows.plainText().removePrefix("Mill ").substringBefore(" ").toInt()
        assertEquals(compiled.cutList.sumOf { it.count }, count, "$design")
      }
    }
  }
}
