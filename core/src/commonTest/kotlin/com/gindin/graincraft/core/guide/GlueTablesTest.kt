package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.Examples.inch
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.fabrication.cutListOf
import com.gindin.graincraft.core.patterns.build
import com.gindin.graincraft.core.patterns.run
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Glue-up stages: strips as tables, the dry-fit that points at them, and Prepare's wording. */
class GlueTablesTest {
  private fun stages(design: BoardDesign): List<Stage> {
    val profile = ShopProfile()
    val result = build(design.grainMode, design.finished, design.pattern, profile)
    val parts = cutListOf(result.recipe, profile)
    return planStages(
      design,
      run(result),
      parts,
      Woods(emptyList()),
      profile,
      Examples.fmt,
    )
  }

  private fun List<Stage>.of(kind: StageKind): Stage = single { it.kind == kind }

  private fun Stage.text(): String = stepTexts.joinToString("\n")

  private val glueTables: List<StageStep.Table>
    get() = stages(Examples.a).of(StageKind.GLUE_PANELS).steps.filterIsInstance<StageStep.Table>()

  @Test
  fun prepareNoLongerMentionsOrder() {
    val prepare = stages(Examples.a).of(StageKind.PREPARE)
    assertTrue(prepare.stepTexts.none { "in order" in it }, prepare.stepTexts.joinToString("\n"))
    assertEquals(
      "Have clamps and cauls ready before you open the glue.",
      prepare.stepTexts.first(),
    )
    assertEquals("Use Titebond III.", prepare.stepTexts[1])
  }

  @Test
  fun glueUpListsStripsAsTable() {
    val tables = glueTables
    assertEquals(2, tables.size)
    assertEquals(
      """Glue up sub-panel 1A from strips 1–4, left to right. It is 6-1/8" wide, with strips """ +
        "1-9/16\" tall and 23\" long.",
      tables[0].intro,
    )
    assertEquals(listOf("Strip", "Wood", "Width"), tables[0].columns)
    assertEquals(
      listOf(
        listOf("1", "Black Walnut", "1-5/8\""),
        listOf("2", "Hard Maple", "1-1/2\""),
        listOf("3", "Black Walnut", "1-1/2\""),
        listOf("4", "Hard Maple", "1-1/2\""),
      ),
      tables[0].rows,
    )
    assertEquals(listOf("5", "6", "7", "8"), tables[1].rows.map { it[0] })
  }

  @Test
  fun glueUpDryFitsFirst() {
    val steps = stages(Examples.a).of(StageKind.GLUE_PANELS).steps
    val dryFit =
      steps.indexOf(
        StageStep.Text(
          "Dry-fit each panel's strips in the order of its table, with the clamps set, before you " +
            "spread any glue.",
        ),
      )
    assertTrue(dryFit >= 0, steps.toString())
    assertTrue(dryFit < steps.indexOfFirst { it is StageStep.Table })
  }

  @Test
  fun oneTableDryFitsAgainstThatTable() {
    assertEquals(
      StageStep.Text(
        "Dry-fit the strips in the order of the table, with the clamps set, before you spread " +
          "any glue.",
      ),
      stages(Examples.b).of(StageKind.GLUE_PANELS).steps.first(),
    )
  }

  @Test
  fun tablesMixedWithOneStripSentencesDryFitAgainstTheTables() {
    assertEquals(
      StageStep.Text(
        "Dry-fit the strips in the order of the tables, with the clamps set, before you spread " +
          "any glue.",
      ),
      stages(Examples.g).of(StageKind.GLUE_PANELS).steps.first(),
    )
  }

  @Test
  fun singleStripPanelStaysASentence() {
    val glue = stages(Examples.g).of(StageKind.GLUE_PANELS)
    assertTrue(
      StageStep.Text(
        """Glue up sub-panel 1A from strip 1: Hard Maple 6-1/8". It is 6-1/8" wide, with """ +
          "strips 1-9/16\" tall and 12\" long.",
      ) in glue.steps,
      glue.stepTexts.joinToString("\n"),
    )
  }

  @Test
  fun aSingleSplitFreeBoardIsATableToo() {
    val glue = stages(Examples.b).of(StageKind.GLUE_PANELS)
    val table = glue.steps.filterIsInstance<StageStep.Table>().single()
    assertEquals(7, table.rows.size)
    assertTrue(table.intro.startsWith("Glue up the board, left to right. It is 8-1/2\" wide"))
  }

  /** A printed length such as `1-3/64"`, in 64ths of an inch. */
  private fun sixtyFourths(text: String): Int {
    val parts = text.removeSuffix("\"").split('-')
    fun fraction(f: String) = f.split('/').let { (n, d) -> n.toInt() * 64 / d.toInt() }
    return parts.sumOf { if ('/' in it) fraction(it) else it.toInt() * 64 }
  }

  @Test
  fun printedStripWidthsAddUpToThePrintedPanel() {
    for ((count, width) in listOf(17 to 8, 13 to 10, 7 to 11)) {
      val strips = List(count) { Strip(if (it % 2 == 0) "black-walnut" else "hard-maple", inch(1)) }
      val design =
        Examples.b.copy(
          finished = Examples.b.finished.copy(width = inch(width)),
          pattern = PatternSpec.Stripes(strips),
        )
      val table =
        stages(design).of(StageKind.GLUE_PANELS).steps.filterIsInstance<StageStep.Table>().single()
      assertTrue("It is $width-1/4\" wide" in table.intro, table.intro)
      assertEquals(width * 64 + 16, table.rows.sumOf { sixtyFourths(it[2]) }, "$count strips")
      // The mill step gives the same widths.
      val milled =
        stages(design).of(StageKind.MILL).steps.filterIsInstance<StageStep.Table>().single()
      val total = milled.rows.sumOf { it[0].toInt() * sixtyFourths(it[2].substringBefore(" ×")) }
      assertEquals(width * 64 + 16, total, "$count strips")
    }
  }

  @Test
  fun brickAndBasketweaveGlueUpsAreTables() {
    val brick = stages(Examples.c).of(StageKind.GLUE_PANELS)
    assertEquals(2, brick.steps.count { it is StageStep.Table })
    assertTrue(brick.stepTexts.any { it.startsWith("Mill MA and MB for the mortar rows") })
    val first = stages(Examples.f).first { it.kind == StageKind.GLUE_PANELS }
    val tables = first.steps.filterIsInstance<StageStep.Table>()
    assertEquals(listOf(15, 15), tables.map { it.rows.size })
  }
}
