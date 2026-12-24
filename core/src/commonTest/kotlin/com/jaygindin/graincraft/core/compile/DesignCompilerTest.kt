package com.jaygindin.graincraft.core.compile

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.Examples.inch
import com.jaygindin.graincraft.core.audit.IssueCode
import com.jaygindin.graincraft.core.audit.audit
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.EdgeTreatments
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.JuiceGroove
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.fabrication.cutListOf
import com.jaygindin.graincraft.core.fabrication.formatBoardFeet
import com.jaygindin.graincraft.core.guide.StageKind
import com.jaygindin.graincraft.core.guide.plainText
import com.jaygindin.graincraft.core.layout.layoutOf
import com.jaygindin.graincraft.core.patterns.build
import com.jaygindin.graincraft.core.patterns.run
import com.jaygindin.graincraft.core.recipe.RecipeError
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.PoreType
import com.jaygindin.graincraft.core.wood.Rgb
import com.jaygindin.graincraft.core.wood.WoodSpecies
import com.jaygindin.graincraft.core.wood.Woods
import com.jaygindin.graincraft.core.wood.derivedTones
import com.jaygindin.graincraft.core.wood.rateCustomWood
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesignCompilerTest {
  private val profile = ShopProfile()
  private val woods = Woods(emptyList())

  private fun compile(design: BoardDesign, userWoods: Woods = woods): CompileResult =
    DesignCompiler.compile(design, userWoods, profile, Examples.fmt)

  private fun ok(design: BoardDesign, userWoods: Woods = woods): CompiledDesign {
    val result = compile(design, userWoods)
    assertTrue(result is CompileResult.Ok, "expected Ok but was $result")
    return result.compiled
  }

  /**
   * The compiled design is what the pattern's builder, one run of its recipe and the readers make
   * of it: the size and notes reached, the layout, cut list and warnings read from the run.
   */
  private fun assertMatchesBuildSteps(design: BoardDesign, compiled: CompiledDesign) {
    val result = build(design.grainMode, design.finished, design.pattern, profile)
    assertEquals(result, compiled.build)
    assertEquals(design.finished, compiled.build.actual)
    assertEquals(emptyList(), compiled.build.notes)
    assertEquals(result.recipe, compiled.run.recipe)
    assertEquals(run(result), compiled.run)
    assertEquals(cutListOf(result.recipe, profile), compiled.cutList)
    assertEquals(layoutOf(compiled.run, result.actual), compiled.layout)
    assertEquals(
      audit(design.grainMode, result.actual, compiled.run, woods, Examples.fmt),
      compiled.issues,
    )
    assertEquals(design, compiled.design)
  }

  private fun CompiledDesign.panels(): List<String> = cutList.flatMap { it.panelNames }.distinct()

  private fun CompiledDesign.boardFeet(): List<String> =
    lumber.bySpecies.map { formatBoardFeet(it.boardFeet) } + formatBoardFeet(lumber.total)

  @Test
  fun exampleA() {
    val compiled = ok(Examples.a)
    assertMatchesBuildSteps(Examples.a, compiled)
    assertEquals(listOf("1A", "1B"), compiled.panels())
    assertEquals(listOf("2.7 BF", "2.7 BF", "5.5 BF"), compiled.boardFeet())
    assertEquals(
      listOf(
        StageKind.BUY_AND_MILL,
        StageKind.PREPARE,
        StageKind.GLUE_PANELS,
        StageKind.FLATTEN_PANELS,
        StageKind.CROSSCUT,
        StageKind.ARRANGE_AND_GLUE,
        StageKind.FLATTEN_BOARD,
        StageKind.TRIM,
        StageKind.FINISH,
      ),
      compiled.kinds(),
    )
  }

  @Test
  fun exampleB() {
    val compiled = ok(Examples.b)
    assertMatchesBuildSteps(Examples.b, compiled)
    assertEquals(listOf("1"), compiled.panels())
    assertEquals(listOf("0.9 BF", "0.7 BF", "0.9 BF", "2.6 BF"), compiled.boardFeet())
    assertEquals(
      listOf(
        StageKind.BUY_AND_MILL,
        StageKind.PREPARE,
        StageKind.GLUE_PANELS,
        StageKind.FLATTEN_PANELS,
        StageKind.TRIM,
        StageKind.FINISH,
      ),
      compiled.kinds(),
    )
  }

  @Test
  fun faceGrainExampleGIsGuidedAsOneLongGrainBoard() {
    val compiled = ok(Examples.exampleG)
    assertMatchesBuildSteps(Examples.exampleG, compiled)
    assertEquals(listOf("1"), compiled.panels())
    assertEquals(
      listOf(
        StageKind.BUY_AND_MILL,
        StageKind.PREPARE,
        StageKind.GLUE_PANELS,
        StageKind.FLATTEN_PANELS,
        StageKind.TRIM,
        StageKind.FINISH,
      ),
      compiled.kinds(),
    )
    val flatten = compiled.stages.single { it.kind == StageKind.FLATTEN_PANELS }
    assertEquals("Flatten the board", flatten.title)
  }

  @Test
  fun bookmatchExampleHIsResawnAndOpenedLikeABook() {
    val compiled = ok(Examples.exampleH)
    assertMatchesBuildSteps(Examples.exampleH, compiled)
    assertEquals(listOf("1"), compiled.panels())
    assertEquals(
      listOf(
        StageKind.BUY_AND_MILL,
        StageKind.PREPARE,
        StageKind.RESAW,
        StageKind.PLANE_SAWN_FACES,
        StageKind.OPEN_THE_BOOK,
        StageKind.FLATTEN_PANELS,
        StageKind.TRIM,
        StageKind.FINISH,
      ),
      compiled.kinds(),
    )
  }

  @Test
  fun removingBandsawMakesBookmatchUnbuildable() {
    val design = Examples.exampleH
    ok(design)
    val noBandsaw = profile.copy(resawMaxHeight = null)
    assertEquals(
      CompileResult.Failed(listOf(CompileError.NoBandsaw)),
      DesignCompiler.compile(design, woods, noBandsaw, Examples.fmt),
    )
    val bandsawBack = noBandsaw.copy(resawMaxHeight = Length.inches(6))
    assertTrue(DesignCompiler.compile(design, woods, bandsawBack, Examples.fmt) is CompileResult.Ok)
  }

  @Test
  fun exampleC() {
    val compiled = ok(Examples.c)
    assertMatchesBuildSteps(Examples.c, compiled)
    assertEquals(listOf("1A", "1B", "MA", "MB"), compiled.panels())
    assertEquals(listOf("5.5 BF", "3.1 BF", "8.6 BF"), compiled.boardFeet())
    assertEquals(compiled.stages.map { it.number }, (1..compiled.stages.size).toList())
    assertTrue(StageKind.ARRANGE_AND_GLUE in compiled.kinds())
  }

  @Test
  fun phase1ExamplesHaveNoWarnings() {
    for (design in listOf(Examples.a, Examples.b, Examples.c)) {
      assertEquals(emptyList(), ok(design).issues, "${design.name}")
    }
  }

  @Test
  fun bladeTiltIsShownInDegrees() {
    assertEquals(
      "Step \"bevel-ripping the blanks\" needs the blade tilted 30°, but your saw tilts only " +
        "22.5°; change the design or raise the blade tilt in Shop.",
      CompileError.BladeTiltTooSteep("bevel-ripping the blanks", 30.0, 22.5).message(Examples.fmt),
    )
  }

  @Test
  fun aRecipeThatFailsIsReportedAsABug() {
    val error = CompileError.RecipeFailed(RecipeError.Gap(1.0))
    assertEquals(
      "GrainCraft could not work out how to build this design. This is a bug; please report it.",
      error.message(Examples.fmt),
    )
  }

  @Test
  fun everyValidDesignRunsItsRecipe() {
    val designs =
      listOf(Examples.a, Examples.b, Examples.c) +
        listOf(inch(6), inch(17), inch(36)).flatMap { length ->
          listOf(Examples.a, Examples.b, Examples.c).map {
            it.copy(finished = it.finished.copy(length = length))
          }
        } +
        Examples.b.copy(grainMode = GrainMode.END_GRAIN) +
        Examples.c.copy(finished = Examples.c.finished.copy(width = inch(24)))
    for (shop in listOf(profile, ShopProfile(planerMaxWidth = inch(6)))) {
      for (design in designs) {
        val result = DesignCompiler.compile(design, woods, shop, Examples.fmt)
        assertTrue(result is CompileResult.Ok, "$result for $design")
      }
    }
  }

  @Test
  fun checkerboardLengthThatSnapsIsLaidOutAtTheFittedSize() {
    val design = Examples.a.copy(finished = Examples.a.finished.copy(length = inch(17)))
    val compiled = ok(design)
    assertEquals(inch(16, 1, 2), compiled.layout.size.length)
    assertTrue(compiled.build.notes.isNotEmpty())
  }

  @Test
  fun unknownSpeciesFails() {
    val design =
      Examples.b.copy(
        pattern =
          PatternSpec.Stripes(
            listOf(Strip("hard-maple", inch(4)), Strip("no-such-wood", inch(4, 1, 4))),
          ),
      )
    assertEquals(
      CompileResult.Failed(listOf(CompileError.UnknownSpecies("no-such-wood"))),
      compile(design),
    )
  }

  @Test
  fun everyUnknownSpeciesIsReportedOnce() {
    val design =
      Examples.c.copy(
        pattern = PatternSpec.Brick("nope-1", "nope-2", inch(3), inch(1, 1, 2), inch(0, 1, 4)),
      )
    assertEquals(
      CompileResult.Failed(
        listOf(CompileError.UnknownSpecies("nope-1"), CompileError.UnknownSpecies("nope-2")),
      ),
      compile(design),
    )
  }

  @Test
  fun everyUnknownBasketweaveWoodIsReportedOnce() {
    val design =
      Examples.f.copy(
        pattern = PatternSpec.Basketweave(listOf("nope-1", "hard-maple", "nope-1"), inch(1, 1, 2)),
      )
    assertEquals(
      CompileResult.Failed(listOf(CompileError.UnknownSpecies("nope-1"))),
      compile(design),
    )
  }

  @Test
  fun exampleFCompiles() {
    val compiled = ok(Examples.f)
    assertEquals(listOf("4.8 BF", "2.2 BF", "7.0 BF"), compiled.boardFeet())
    assertTrue(compiled.issues.any { it.code == IssueCode.TWO_GENERATION_CURE })
  }

  @Test
  fun examplesEAndE2Compile() {
    val e = ok(Examples.e)
    assertEquals(listOf("4.0 BF", "4.0 BF", "8.0 BF"), e.boardFeet())
    assertTrue(e.issues.any { it.code == IssueCode.TWO_GENERATION_CURE })
    // The pieces the V's and glue lines cut are small, but every stripe is 1/2" across.
    assertTrue(e.issues.none { it.code == IssueCode.STRIP_TOO_THIN }, "${e.issues}")
    assertEquals(listOf("6.1 BF", "5.8 BF", "11.9 BF"), ok(Examples.e2).boardFeet())
  }

  @Test
  fun exampleDCompiles() {
    val d = ok(Examples.d)
    assertEquals(listOf("2.4 BF", "2.4 BF", "3.9 BF", "8.7 BF"), d.boardFeet())
    assertEquals(StageKind.RIP_BEVELS, d.stages[2].kind)
    // A single glue-up of bevelled strips: nothing is ripped from a glued panel.
    assertTrue(d.issues.none { it.code == IssueCode.TWO_GENERATION_CURE }, "${d.issues}")
  }

  @Test
  fun cubeMessagesNameTheBounds() {
    assertEquals(
      "The cube edge must be between 1/2\" and 2\".",
      CompileError.OutOfRange("targetEdge", inch(0, 1, 2), inch(2)).message(Examples.fmt),
    )
  }

  @Test
  fun exampleGCompiles() {
    val compiled = ok(Examples.g)
    assertEquals(listOf("4.1 BF", "3.4 BF", "0.7 BF", "8.2 BF"), compiled.boardFeet())
    assertTrue(compiled.issues.none { it.code == IssueCode.MANY_PANELS })
  }

  @Test
  fun exampleHCompilesWithItsEdgeSliverInfo() {
    val compiled = ok(Examples.h)
    assertEquals(
      listOf("black-walnut", "hard-maple", "american-cherry").sorted(),
      compiled.cutList.map { it.speciesId }.distinct().sorted(),
    )
    assertTrue(compiled.issues.any { it.code == IssueCode.EDGE_SLIVER })
  }

  @Test
  fun everyUnknownChaoticWoodIsReportedOnce() {
    val chaotic = Examples.h.pattern as PatternSpec.Chaotic
    val design =
      Examples.h.copy(pattern = chaotic.copy(species = listOf("nope-1", "hard-maple", "nope-1")))
    assertEquals(
      CompileResult.Failed(listOf(CompileError.UnknownSpecies("nope-1"))),
      compile(design),
    )
  }

  @Test
  fun everyUnknownPaletteWoodIsReportedOnce() {
    val grid = Examples.g.pattern as PatternSpec.PixelGrid
    val design =
      Examples.g.copy(pattern = grid.copy(palette = listOf("nope-1", "nope-1", "hard-maple")))
    assertEquals(
      CompileResult.Failed(listOf(CompileError.UnknownSpecies("nope-1"))),
      compile(design),
    )
  }

  @Test
  fun outOfRangeFails() {
    val design = Examples.b.copy(finished = Examples.b.finished.copy(length = inch(40)))
    assertEquals(
      CompileResult.Failed(listOf(CompileError.OutOfRange("length", inch(6), inch(36)))),
      compile(design),
    )
  }

  @Test
  fun noValidSplitFails() {
    val narrow = ShopProfile(planerMaxWidth = inch(1))
    val result = DesignCompiler.compile(Examples.b, woods, narrow, Examples.fmt)
    assertEquals(CompileResult.Failed(listOf(CompileError.NoValidSplit("1", inch(1)))), result)
  }

  @Test
  fun shopChangeMakesDesignUnbuildable() {
    val design =
      Examples.a.copy(
        finished = Examples.a.finished.copy(length = inch(10), width = inch(5)),
        pattern = PatternSpec.Checkerboard("black-walnut", "hard-maple", inch(2, 1, 2)),
      )
    fun compileWith(depth: Length) =
      DesignCompiler.compile(design, woods, ShopProfile(maxCutDepth = depth), Examples.fmt)
    assertTrue(compileWith(inch(3)) is CompileResult.Ok)
    assertEquals(
      CompileResult.Failed(
        listOf(
          CompileError.CutTooDeep("crosscutting panel 1 into slices", inch(2, 1, 2), inch(2)),
        ),
      ),
      compileWith(inch(2)),
    )
    assertTrue(compileWith(inch(3)) is CompileResult.Ok)
  }

  @Test
  fun embeddedCustomWoodIsUsed() {
    val olive =
      WoodSpecies(
        id = "custom-olive",
        name = "Olive",
        botanicalName = "Olea europaea",
        jankaLbf = 2700,
        raw = derivedTones(Rgb.hex("#C8B27A")),
        oiled = derivedTones(Rgb.hex("#A88F55")),
        poreType = PoreType.DIFFUSE,
        oily = false,
        bleedsColor = false,
        irritant = false,
        suitability = rateCustomWood(2700, PoreType.DIFFUSE, oily = false, irritant = false),
        notes = emptyList(),
        custom = true,
      )
    val design =
      Examples.b.copy(
        pattern =
          PatternSpec.Stripes(
            listOf(Strip("custom-olive", inch(4)), Strip("hard-maple", inch(4, 1, 4))),
          ),
        embeddedCustomWoods = listOf(olive),
      )
    val compiled = ok(design)
    val buy = compiled.stages.single { it.kind == StageKind.BUY_AND_MILL }
    assertTrue(
      buy.steps.map { it.plainText() }.any { "Olive" in it },
      "steps were ${buy.steps.map { it.plainText() }}",
    )
  }

  @Test
  fun isDeterministic() {
    for (design in listOf(Examples.a, Examples.b, Examples.c)) {
      assertEquals(compile(design), compile(design))
    }
  }

  @Test
  fun errorMessagesAreSentencesWithFormattedMeasurements() {
    val errors =
      listOf(
        CompileError.OutOfRange("length", inch(6), inch(36)),
        CompileError.PatternNotAllowedInGrain(GrainMode.EDGE_GRAIN),
        CompileError.NoStrips,
        CompileError.NonPositiveWidth(2),
        CompileError.NonPositiveDimension("targetCell"),
        CompileError.UnknownSpecies("no-such-wood"),
        CompileError.NoValidSplit("1", inch(12)),
        CompileError.BladeTiltTooSteep("ripping the walnut blanks", 52.5, 45.0),
        CompileError.CutTooDeep("crosscutting panel 1 into slices", inch(3, 1, 2), inch(3)),
      )
    for (error in errors) {
      val message = error.message(Examples.fmt)
      assertTrue(message.first().isUpperCase() && message.endsWith("."), message)
    }
    assertTrue(
      "6\"" in errors[0].message(Examples.fmt) && "36\"" in errors[0].message(Examples.fmt),
    )
    assertTrue("Strip 3" in errors[3].message(Examples.fmt))
    assertTrue("cell size" in errors[4].message(Examples.fmt))
    assertTrue("no-such-wood" in errors[5].message(Examples.fmt))
    assertTrue("12\"" in errors[6].message(Examples.fmt))
    assertTrue("52.5" in errors[7].message(Examples.fmt))
    assertTrue("45" in errors[7].message(Examples.fmt))
    assertTrue("crosscutting panel 1 into slices" in errors[8].message(Examples.fmt))
    assertTrue("3-1/2\"" in errors[8].message(Examples.fmt))
  }

  @Test
  fun tinyAndHugeElementsFailThroughCompile() {
    val cell =
      Examples.a.copy(
        pattern = PatternSpec.Checkerboard("black-walnut", "hard-maple", Length.millimetres(1.0)),
      )
    val tinyStrip =
      Examples.b.copy(
        pattern = PatternSpec.Stripes(listOf(Strip("black-walnut", Length.inchesApprox(1e-6)))),
      )
    val hugeStrip =
      Examples.b.copy(
        finished = Examples.b.finished.copy(width = inch(24)),
        pattern = PatternSpec.Stripes(listOf(Strip("black-walnut", inch(300)))),
      )
    for (design in listOf(cell, tinyStrip, hugeStrip)) {
      assertTrue(compile(design) is CompileResult.Failed, "expected Failed for ${design.pattern}")
    }
  }

  @Test
  fun aGrooveTooWideForTheBoardIsAWarningNotAFailure() {
    val groove = JuiceGroove(width = inch(6), depth = inch(0, 1, 4), inset = inch(1))
    val design = Examples.b.copy(edges = EdgeTreatments(juiceGroove = groove))
    val compiled = ok(design)
    assertTrue(compiled.issues.any { it.code == IssueCode.JUICE_GROOVE_DOES_NOT_FIT })
  }

  @Test
  fun elementRangeMessagesNameTheField() {
    val cell = CompileError.OutOfRange("targetCell", inch(0, 1, 4), inch(36)).message(Examples.fmt)
    assertEquals("The cell size must be between 1/4\" and 36\".", cell)
    val fine = UnitFormatter(LengthUnit.INCH, FractionPrecision.THIRTY_SECOND)
    val strip = CompileError.StripOutOfRange(1, inch(0, 1, 32), inch(36)).message(fine)
    assertEquals("Strip 2 must be between 1/32\" and 36\" wide on the finished board.", strip)
    assertEquals(
      "A basketweave cell needs 2 to 5 strips.",
      CompileError.CellStripCount(2, 5).message(Examples.fmt),
    )
    assertEquals(
      listOf(
        "The pixel grid needs 1 to 144 columns.",
        "The pixel grid needs 1 to 144 rows.",
        "The pixel grid needs 1 to 8 woods in its palette.",
        "Each cell must be at least 1/4\" across: use fewer columns or a wider board.",
        "The pixel grid has 79 cells but needs 80, one for each column of each row.",
        "Cell 18 is painted with a wood that is not in the palette.",
        "The length the grid's rows make must be between 6\" and 36\".",
      ),
      listOf(
          CompileError.GridCountOutOfRange("columns", 1, 144),
          CompileError.GridCountOutOfRange("rows", 1, 144),
          CompileError.GridCountOutOfRange("palette", 1, 8),
          CompileError.CellTooSmall(inch(0, 1, 4)),
          CompileError.GridCellCount(80, 79),
          CompileError.PaintOutOfPalette(17),
          CompileError.OutOfRange("gridLength", inch(6), inch(36)),
        )
        .map { it.message(Examples.fmt) },
    )
    assertEquals(
      listOf(
        "A chaotic board needs 2 to 4 species.",
        """The minimum strip width (1-1/16") must be no more than the maximum (1"), with at """ +
          "least one whole 1/16\" from one to the other.",
        "The minimum strip width must be between 1/4\" and 2\".",
        "The maximum strip width must be between 1/4\" and 2\".",
        "The maximum row shift must be between 0\" and 2\".",
      ),
      listOf(
          CompileError.SpeciesCount(2, 4),
          CompileError.WidthRangeEmpty(inch(1, 1, 16), inch(1)),
          CompileError.OutOfRange("minWidth", inch(0, 1, 4), inch(2)),
          CompileError.OutOfRange("maxWidth", inch(0, 1, 4), inch(2)),
          CompileError.OutOfRange("maxShift", Length.ZERO, inch(2)),
        )
        .map { it.message(Examples.fmt) },
    )
  }

  @Test
  fun chevronMessagesNameTheBounds() {
    assertEquals(
      listOf(
        "A chevron's stripe period needs 2 to 8 strips.",
        "The stripe angle must be a whole number of degrees from 30° to 60°.",
        "The column width must be between 1/2\" and 4\".",
      ),
      listOf(
          CompileError.StripeCount(2, 8),
          CompileError.AngleOutOfRange(30, 60),
          CompileError.OutOfRange("targetColumn", inch(0, 1, 2), inch(4)),
        )
        .map { it.message(Examples.fmt) },
    )
  }

  private fun CompiledDesign.kinds(): List<StageKind> = stages.map { it.kind }
}
