package com.jaygindin.graincraft.core.recipe

import com.jaygindin.graincraft.core.design.FlatteningMethod
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Polygon
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.shop.FlatteningTool
import com.jaygindin.graincraft.core.shop.LongGrainFlattening
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RecipeEngineTest {
  private val inch = Length.NM_PER_INCH.toDouble()

  private fun inches(x: Double) = x * inch

  private fun strip(id: Int, x0: Double, y0: Double, x1: Double, y1: Double) =
    SourceStrip(
      id = id,
      speciesId = "maple",
      profile = Polygon.rect(inches(x0), inches(y0), inches(x1), inches(y1)),
      role = StripRole.PLAIN,
      woodRole = 0,
      seedIndex = id,
    )

  private fun mill(length: Length, vararg strips: SourceStrip) =
    MilledPart(
      speciesId = "maple",
      count = strips.size,
      width = Length.inches(1),
      height = Length.inches(1),
      length = length,
      strips = strips.toList(),
      panelNames = listOf("panel"),
    )

  /** A 1" square board strip, id 99, so a test can check a step without building a whole board. */
  private val boardStrip = strip(99, 0.0, 0.0, 1.0, 1.0)
  private val boardRect = Rect2(0.0, 0.0, inch, inch)

  private fun run(steps: List<Step>, board: String = "s99", finished: Rect2 = boardRect) =
    RecipeEngine.run(Recipe(steps, board, View.END_GRAIN_FACE), finished)

  private fun ok(result: RecipeEngine.Result) = assertIs<RecipeEngine.Result.Ok>(result).run

  private fun failure(result: RecipeEngine.Result) =
    assertIs<RecipeEngine.Result.Failed>(result).error

  private fun assertRect(expected: Rect2, actual: Rect2, tolerance: Double = 1e-3) {
    assertEquals(expected.x0, actual.x0, tolerance, "x0")
    assertEquals(expected.y0, actual.y0, tolerance, "y0")
    assertEquals(expected.x1, actual.x1, tolerance, "x1")
    assertEquals(expected.y1, actual.y1, tolerance, "y1")
  }

  private fun rect(x0: Double, y0: Double, x1: Double, y1: Double) =
    Rect2(inches(x0), inches(y0), inches(x1), inches(y1))

  private fun place(name: String, t: Affine2 = Affine2.IDENTITY) = Placement(name, t)

  private fun glue(into: String, vararg placements: Placement) =
    Step.Glue(into, placements.toList(), ArrangeRule.PANEL)

  @Test
  fun millMakesOneAssemblyPerStrip() {
    val a = strip(1, 0.0, 0.0, 1.0, 2.0)
    val b = strip(2, 1.0, 0.0, 2.0, 2.0)
    val length = Length.inches(20)
    val result =
      ok(run(listOf(Step.Mill(listOf(mill(length, a, b), mill(Length.inches(3), boardStrip))))))

    assertEquals(setOf("s1", "s2", "s99"), result.assemblies.keys)
    val s2 = result.assemblies.getValue("s2")
    assertEquals(length, s2.length)
    assertEquals(1, s2.parts.size)
    assertEquals(b, s2.parts.single().strip)
    assertEquals(b.profile, s2.parts.single().shape)
    assertEquals(Affine2.IDENTITY, s2.parts.single().fromStrip)
    assertEquals(Length.inches(3), result.assemblies.getValue("s99").length)
  }

  @Test
  fun glueTransformsParts() {
    // A 1" × 2" strip turned a quarter counter-clockwise lies on [-2, 0] × [0, 1]; moved 2" right
    // it is [0, 2] × [0, 1], and the second glue lifts the whole panel 1".
    val turned = Affine2.translate(inches(2.0), 0.0) * Affine2.rotateQuarterTurns(1)
    val lifted = Affine2.translate(0.0, inch)
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(10), strip(1, 0.0, 0.0, 1.0, 2.0)))),
        glue("panel", place("s1", turned)),
        glue("board", place("panel", lifted)),
      )
    val result = ok(run(steps, board = "board", finished = rect(0.0, 1.0, 2.0, 2.0)))

    val part = result.assemblies.getValue("board").parts.single()
    assertRect(rect(0.0, 1.0, 2.0, 2.0), part.shape.bounds())
    assertEquals(lifted * turned, part.fromStrip)
    assertEquals(Vec2(inches(2.0), inches(1.0)), part.fromStrip.apply(Vec2(0.0, 0.0)))
    assertEquals(Length.inches(10), result.assemblies.getValue("board").length)
  }

  @Test
  fun glueOverlapFails() {
    val millStep =
      Step.Mill(listOf(mill(Length.inches(10), strip(1, 0.0, 0.0, 1.0, 1.0), boardStrip)))
    fun gluedWithGap(gapNm: Double) =
      run(
        listOf(
          millStep,
          glue("panel", place("s1"), place("s1", Affine2.translate(inch + gapNm, 0.0))),
        ),
      )

    val error = assertIs<RecipeError.Overlap>(failure(gluedWithGap(-2_000.0)))
    assertEquals(1, error.step)
    assertEquals(2_000.0 * inch, error.area, 1e3)
    // Half a micron of overlap is within the tolerance.
    ok(gluedWithGap(-500.0))
  }

  @Test
  fun glueLengthMismatchFails() {
    val steps =
      listOf(
        Step.Mill(
          listOf(
            mill(Length.inches(10), strip(1, 0.0, 0.0, 1.0, 1.0)),
            mill(Length(Length.inches(10).nanometres + 2_000), strip(2, 1.0, 0.0, 2.0, 1.0)),
            mill(Length(Length.inches(10).nanometres + 500), strip(3, 2.0, 0.0, 3.0, 1.0)),
          ),
        ),
        glue("close", place("s1"), place("s3")),
        glue("panel", place("s1"), place("s2")),
      )

    val error = assertIs<RecipeError.LengthMismatch>(failure(run(steps)))
    assertEquals(2, error.step)
    assertEquals(Length.inches(10), error.expected)
    assertEquals(Length(Length.inches(10).nanometres + 2_000), error.actual)
  }

  @Test
  fun unknownAssemblyFails() {
    val steps = listOf(Step.Mill(listOf(mill(Length.inches(1), boardStrip))), glue("p", place("x")))
    assertEquals(RecipeError.UnknownAssembly(1, "x"), failure(run(steps)))
    val noBoard = listOf(Step.Mill(listOf(mill(Length.inches(1), boardStrip))))
    assertEquals(RecipeError.UnknownAssembly(1, "board"), failure(run(noBoard, board = "board")))
  }

  @Test
  fun crosscutCopiesAndShortens() {
    fun cut(panelLength: Length) =
      run(
        listOf(
          Step.Mill(listOf(mill(panelLength, boardStrip))),
          Step.Crosscut(
            from = "s99",
            count = 3,
            thickness = Length.inches(1, 5, 8),
            kerf = Length.inches(0, 1, 8),
            names = listOf("r0", "r1", "r2"),
            depth = Length.inches(1),
          ),
        ),
        board = "r1",
      )

    val result = ok(cut(Length.inches(6, 1, 4)))
    for (i in 0..2) {
      val slice = result.assemblies.getValue("r$i")
      assertEquals(Length.inches(1, 5, 8), slice.length)
      assertEquals(i, slice.parts.single().sliceIndex)
      assertEquals(boardStrip.profile, slice.parts.single().shape)
    }
    // Exactly 3 × (1-5/8 + 1/8) = 5-1/4 is enough; 1/64 less is not.
    ok(cut(Length.inches(5, 1, 4)))
    assertEquals(
      RecipeError.TooShort(1, Length.inches(5, 1, 4), Length.inches(5, 15, 64)),
      failure(cut(Length.inches(5, 15, 64))),
    )
  }

  @Test
  fun flattenLongGrainRemovesHalfAllowanceEachFace() {
    val tool = LongGrainFlattening(FlatteningTool.PLANER, Length.inches(13), Length.inches(0, 1, 4))
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(10), strip(1, 0.0, 0.0, 1.0, 2.0)))),
        glue("panel", place("s1")),
        Step.FlattenLongGrain("panel", Length.inches(1, 1, 2), Length.inches(0, 1, 4), tool),
      )
    val result = ok(run(steps, board = "panel", finished = rect(0.0, 0.0, 1.0, 1.5)))

    val part = result.assemblies.getValue("panel").parts.single()
    assertRect(rect(0.0, 0.0, 1.0, 1.5), part.shape.bounds())
    assertEquals(Affine2.translate(0.0, -inches(0.125)), part.fromStrip)
  }

  @Test
  fun ripAssemblyRemovesKerfBand() {
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(10), strip(1, 0.0, 0.0, 4.0, 4.0)))),
        Step.RipAssembly(
          from = "s1",
          lines = listOf(RipLine(Vec2(0.0, inches(2.0)), Vec2(1.0, 0.0))),
          kerf = Length.inches(0, 1, 8),
          names = listOf("low", "high"),
          depth = Length.inches(4),
        ),
      )
    val result = ok(run(steps, board = "low", finished = rect(0.0, 0.0, 4.0, 1.9375)))

    assertRect(
      rect(0.0, 0.0, 4.0, 1.9375),
      result.assemblies.getValue("low").parts[0].shape.bounds(),
    )
    assertRect(
      rect(0.0, 2.0625, 4.0, 4.0),
      result.assemblies.getValue("high").parts[0].shape.bounds(),
    )
    assertEquals(Length.inches(10), result.assemblies.getValue("high").length)
  }

  @Test
  fun ripAtFortyFiveDegrees() {
    // A 4" square cut along its diagonal with a 1/8" kerf: each half is the corner triangle whose
    // height drops from 2√2" to 2√2" − 1/16", so its area is 8 × (1 − (1/16) / (2√2))² sq in.
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(10), strip(1, 0.0, 0.0, 4.0, 4.0), boardStrip))),
        Step.RipAssembly(
          from = "s1",
          lines = listOf(RipLine(Vec2(inches(2.0), inches(2.0)), Vec2(1.0, 1.0))),
          kerf = Length.inches(0, 1, 8),
          names = listOf("a", "b"),
          depth = Length.inches(4),
        ),
      )
    val result = ok(run(steps))

    val expected = 8.0 * (1 - 0.0625 / (2 * sqrt(2.0))).let { it * it } * inch * inch
    val tolerance = RecipeEngine.TOLERANCE_NM * 16 * inch
    val a = result.assemblies.getValue("a").parts.single().shape
    val b = result.assemblies.getValue("b").parts.single().shape
    assertEquals(expected, a.area(), tolerance)
    assertEquals(expected, b.area(), tolerance)
    // The common normal of a line along (1, 1) is (−1, 1): "a" has the lower offset, below y = x.
    assertTrue(a.points.all { it.y <= it.x + 1e-3 })
    assertTrue(b.points.all { it.y >= it.x - 1e-3 })
  }

  @Test
  fun ripRejectsNonParallelLines() {
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(10), boardStrip))),
        Step.RipAssembly(
          from = "s99",
          lines =
            listOf(
              RipLine(Vec2(0.0, inches(0.5)), Vec2(1.0, 0.0)),
              RipLine(Vec2(inches(0.5), 0.0), Vec2(0.0, 1.0)),
            ),
          kerf = Length.ZERO,
          names = listOf("a", "b", "c"),
          depth = Length.inches(1),
        ),
      )
    val error = assertIs<RecipeError.InvalidStep>(failure(run(steps)))
    assertEquals(1, error.step)
  }

  @Test
  fun splitGroupsPartsByIndex() {
    val steps =
      listOf(
        Step.Mill(
          listOf(
            mill(
              Length.inches(10),
              strip(1, 0.0, 0.0, 1.0, 1.0),
              strip(2, 1.0, 0.0, 2.0, 1.0),
              strip(3, 2.0, 0.0, 3.0, 1.0),
            ),
          ),
        ),
        glue("panel", place("s1"), place("s2"), place("s3")),
        Step.Split("panel", listOf(listOf(0, 1), listOf(2)), listOf("left", "right")),
      )
    val result = ok(run(steps, board = "left", finished = rect(0.0, 0.0, 2.0, 1.0)))

    assertEquals(listOf(1, 2), result.assemblies.getValue("left").parts.map { it.strip.id })
    assertEquals(listOf(3), result.assemblies.getValue("right").parts.map { it.strip.id })
    assertEquals(Length.inches(10), result.assemblies.getValue("right").length)
  }

  @Test
  fun trimClipsAndTranslates() {
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(10), strip(1, 0.0, 0.0, 4.0, 3.0)))),
        Step.Trim("s1", rect(0.5, 0.5, 3.5, 2.5), ends = false),
      )
    val result = ok(run(steps, board = "s1", finished = rect(0.0, 0.0, 3.0, 2.0)))

    val part = result.assemblies.getValue("s1").parts.single()
    assertRect(rect(0.0, 0.0, 3.0, 2.0), part.shape.bounds())
    assertEquals(Affine2.translate(-inches(0.5), -inches(0.5)), part.fromStrip)
  }

  @Test
  fun gapDetected() {
    val steps = listOf(Step.Mill(listOf(mill(Length.inches(1), boardStrip))))

    val error = assertIs<RecipeError.Gap>(failure(run(steps, finished = rect(0.0, 0.0, 2.0, 1.0))))
    assertEquals(inch * inch, error.area, 1e3)
    // Half a micron short along one side is within the tolerance.
    ok(run(steps, finished = Rect2(0.0, 0.0, inch + 500.0, inch)))
  }

  @Test
  fun boardOverlapDetected() {
    // A split that lists a part twice is the one way overlapping parts reach the board without
    // a glue-up, so the final check runs on every pair of the board's parts.
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(1), boardStrip))),
        Step.Split("s99", listOf(listOf(0, 0)), listOf("twice")),
      )
    val error = assertIs<RecipeError.Overlap>(failure(run(steps, board = "twice")))
    assertEquals(2, error.step)
    assertEquals(inch * inch, error.area, 1e3)
  }

  @Test
  fun tooManyParts() {
    // One strip placed over and over: the glue-up counts its parts before transforming any.
    val over = RecipeEngine.MAX_PARTS + 1
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(1), boardStrip))),
        Step.Glue("board", List(over) { place("s99") }, ArrangeRule.PANEL),
      )
    // The milled strip and the glue-up's copies.
    assertEquals(RecipeError.TooManyParts(over + 1), failure(run(steps, board = "board")))
  }

  @Test
  fun crosscutCountsPartsBeforeCopying() {
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(1_000), boardStrip))),
        Step.Crosscut(
          from = "s99",
          count = RecipeEngine.MAX_PARTS + 1,
          thickness = Length(1_000),
          kerf = Length.ZERO,
          names = List(RecipeEngine.MAX_PARTS + 1) { "r$it" },
          depth = Length.inches(1),
        ),
      )
    // The milled board strip and its MAX_PARTS + 1 slices.
    assertEquals(RecipeError.TooManyParts(RecipeEngine.MAX_PARTS + 2), failure(run(steps)))
  }

  @Test
  fun partLimitCountsTheWholeRun() {
    val count = RecipeEngine.MAX_PARTS * 3 / 5
    fun slices(prefix: String) =
      Step.Crosscut(
        from = "s99",
        count = count,
        thickness = Length(1_000),
        kerf = Length.ZERO,
        names = List(count) { "$prefix$it" },
        depth = Length.inches(1),
      )
    val mill = Step.Mill(listOf(mill(Length.inches(30), boardStrip)))

    // Each crosscut alone is under the limit; together they are 1 + 2 × 3/5 of it.
    ok(run(listOf(mill, slices("a"))))
    assertEquals(
      RecipeError.TooManyParts(1 + 2 * count),
      failure(run(listOf(mill, slices("a"), slices("b")))),
    )
  }

  @Test
  fun partLimitCountsAReplacedAssemblyOnce() {
    // 1 strip, `count` slices and a `count`-part panel make 60% of the limit; flattening the panel
    // in place three times replaces it, so the run stays there. Counting each replacement again
    // would take it past the limit.
    val count = RecipeEngine.MAX_PARTS * 3 / 10
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(10), boardStrip))),
        Step.Crosscut("s99", count, Length(1_000), Length.ZERO, List(count) { "r$it" }, Length(1)),
        Step.Glue(
          "panel",
          List(count) { place("r$it", Affine2.translate(it * inch, 0.0)) },
          ArrangeRule.SAME_WAY,
        ),
      ) + List(3) { Step.FlattenEndGrain("panel", FlatteningMethod.DRUM_SANDER, Length(1)) }
    ok(run(steps))
  }

  @Test
  fun partLimitCatchesAStepThatDoesNotCountAhead() {
    // A split builds its groups before they are counted; the map's total still stops it.
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(1), boardStrip))),
        Step.Split("s99", listOf(List(RecipeEngine.MAX_PARTS + 1) { 0 }), listOf("many")),
      )
    assertEquals(RecipeError.TooManyParts(RecipeEngine.MAX_PARTS + 2), failure(run(steps)))
  }

  @Test
  fun endGrainFlattenBothFacesShortensTwice() {
    fun flatten(bothFaces: Boolean, length: Length = Length.inches(2)) =
      run(
        listOf(
          Step.Mill(listOf(mill(length, boardStrip))),
          Step.FlattenEndGrain(
            "s99",
            FlatteningMethod.DRUM_SANDER,
            Length.inches(0, 1, 16),
            bothFaces,
          ),
        ),
      )

    assertEquals(Length.inches(1, 7, 8), ok(flatten(true)).assemblies.getValue("s99").length)
    assertEquals(Length.inches(1, 15, 16), ok(flatten(false)).assemblies.getValue("s99").length)
    assertEquals(
      RecipeError.TooShort(1, Length.inches(0, 1, 8), Length.inches(0, 1, 8)),
      failure(flatten(true, Length.inches(0, 1, 8))),
    )
  }

  @Test
  fun resawSplitsThroughThicknessAndCleansSawnFaces() {
    // A 5-1/2" × 1-3/4" blank, moved 1" right and 1/4" up, so its transform has to carry through
    // and the cut's place in the strip differs from its place in the assembly.
    val blank = strip(1, 0.0, 0.0, 5.5, 1.75)
    val moved = Affine2.translate(inches(1.0), inches(0.25))
    val steps =
      listOf(
        Step.Mill(listOf(mill(Length.inches(18), blank))),
        Step.Glue("blank", listOf(place("s1", moved)), ArrangeRule.PANEL),
        Step.Resaw(
          from = "blank",
          names = listOf("top", "bottom"),
          kerf = Length.inches(0, 1, 16),
          cleanup = Length.inches(0, 1, 32),
        ),
      )
    val result = ok(run(steps, board = "bottom", finished = rect(1.0, 0.25, 6.5, 1.0625)))

    // (1-3/4 − 1/16) / 2 = 27/32 each, less 1/32 off each sawn face: 13/16.
    val top = result.assemblies.getValue("top").parts.single()
    val bottom = result.assemblies.getValue("bottom").parts.single()
    assertRect(rect(1.0, 1.1875, 6.5, 2.0), top.shape.bounds())
    assertRect(rect(1.0, 0.25, 6.5, 1.0625), bottom.shape.bounds())
    for (half in listOf(top, bottom)) {
      assertEquals(blank, half.strip)
      assertEquals(moved, half.fromStrip)
      // Both halves are drawn at the middle of the kerf, 7/8" up the blank's own strip.
      assertEquals(inches(0.875), checkNotNull(half.sawnAt), 1e-3)
    }
    assertEquals(Length.inches(18), result.assemblies.getValue("top").length)
    // The top half's sawn face is its bottom: the blank's own top face is left as it was.
    assertEquals(inches(2.0), top.shape.bounds().y1, 1e-3)
  }

  @Test
  fun resawNeedsTwoNamesAndRoomForTheKerf() {
    fun resaw(names: List<String>, kerf: Length) =
      run(
        listOf(
          Step.Mill(listOf(mill(Length.inches(18), boardStrip))),
          Step.Resaw("s99", names, kerf, Length.inches(0, 1, 32)),
        ),
      )
    assertIs<RecipeError.InvalidStep>(failure(resaw(listOf("top"), Length.inches(0, 1, 16))))
    assertIs<RecipeError.InvalidStep>(failure(resaw(listOf("top", "bottom"), Length.inches(1))))
  }
}
