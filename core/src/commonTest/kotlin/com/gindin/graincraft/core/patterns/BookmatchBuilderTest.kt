package com.gindin.graincraft.core.patterns

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.message
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.fabrication.CompileError
import com.gindin.graincraft.core.fabrication.cutListOf
import com.gindin.graincraft.core.geometry.Rect2
import com.gindin.graincraft.core.layout.layoutOf
import com.gindin.graincraft.core.recipe.ArrangeRule
import com.gindin.graincraft.core.recipe.RecipeEngine
import com.gindin.graincraft.core.recipe.Step
import com.gindin.graincraft.core.recipe.View
import com.gindin.graincraft.core.shop.FlatteningTool
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BookmatchBuilderTest {
  private fun nm(l: Length) = l.nanometres.toDouble()

  private fun length(x: Double) = Length(x.roundToLong())

  private fun built(d: BoardDesign, profile: ShopProfile = ShopProfile()) =
    build(d.grainMode, d.finished, d.pattern, profile)

  private fun failed(d: BoardDesign, profile: ShopProfile = ShopProfile()) =
    assertIs<BuildOutcome.Failed>(outcome(d.grainMode, d.finished, d.pattern, profile)).error

  private fun BuildResult.book(): Step.Glue =
    recipe.stepsOf<Step.Glue>().single { it.rule == ArrangeRule.BOOK_OPENED }

  /** Each named assembly's thickness after the run, in its own coordinates. */
  private fun BuildResult.thickness(name: String): Length {
    val parts = run(this).assemblies.getValue(name).parts
    return length(parts.maxOf { it.shape.bounds().y1 } - parts.minOf { it.shape.bounds().y0 })
  }

  private fun BoardDesign.with(width: Length? = null, thickness: Length? = null) =
    copy(
      finished =
        finished.copy(
          width = width ?: finished.width,
          thickness = thickness ?: finished.thickness,
        ),
    )

  @Test
  fun exampleH_bookmatchWithASeam() {
    val h = Examples.exampleH
    val r = built(h)
    val recipe = r.recipe
    assertEquals(View.FACE_GRAIN_TOP, recipe.view)
    assertEquals(h.finished, r.actual)
    assertEquals(
      listOf(WoodRole("Wood", RoleKind.MAIN), WoodRole("Seam", RoleKind.ACCENT)),
      r.roles,
    )

    // h = (11 + 1/4 − 1/4) / 2 = 5-1/2; B = 2 × 13/16 + 1/16 + 2 × 1/32 = 1-3/4.
    val parts = recipe.mill().parts
    assertEquals(listOf("black-walnut", "hard-maple"), parts.map { it.speciesId })
    assertEquals(listOf(1, 1), parts.map { it.count })
    assertEquals(listOf(inch(5, 1, 2), inch(0, 1, 4)), parts.map { it.width })
    assertEquals(listOf(inch(1, 3, 4), inch(0, 13, 16)), parts.map { it.height })
    assertTrue(parts.all { it.length == inch(18) })
    val cut = cutListOf(recipe, ShopProfile())
    assertEquals(listOf(Nominal.EIGHT_QUARTER, Nominal.FOUR_QUARTER), cut.map { it.stock })
    assertEquals(listOf(inch(1, 3, 4), inch(0, 13, 16)), cut.map { it.fromThickness })

    val resaw = recipe.stepsOf<Step.Resaw>().single()
    assertEquals("s0", resaw.from)
    assertEquals(inch(0, 1, 16), resaw.kerf)
    assertEquals(inch(0, 1, 32), resaw.cleanup)
    // Each half is (1-3/4 − 1/16) / 2 = 27/32 off the saw, planed 1/32 to 13/16.
    assertEquals(inch(0, 27, 32), resaw.sawnHalf(inch(1, 3, 4)))
    for (half in resaw.names) assertEquals(inch(0, 13, 16), r.thickness(half))

    // Half, seam, half: 5-1/2 + 1/4 + 5-1/2 = 11-1/4, under the 13" planer.
    val book = r.book()
    assertEquals("1", book.into)
    assertEquals(listOf(resaw.names[1], "s1", resaw.names[0]), book.placements.map { it.assembly })
    assertRotated180(book.placements[2].transform, "the opened top half")
    assertEquals(inch(11, 1, 4), r.panelWidth("1"))
    assertTrue(recipe.stepsOf<Step.Split>().isEmpty())
    val flatten = recipe.flatten("1")
    assertEquals(inch(0, 3, 4), flatten.to)
    assertEquals(inch(0, 1, 16), flatten.allowance)
    assertEquals(FlatteningTool.PLANER, flatten.tool.tool)
    val trim = recipe.stepsOf<Step.Trim>().single()
    assertEquals(Rect2(nm(inch(0, 1, 8)), 0.0, nm(inch(11, 1, 8)), nm(inch(0, 3, 4))), trim.keep)
    assertTrue(trim.ends)

    // The seam is at the centre, 5-3/8 from each finished edge.
    val layout = layoutOf(run(r), r.actual)
    val across =
      layout.pieces.map { p -> p.speciesId to p.polygon.let { pts -> pts.minOf { it.y } } }
    assertEquals(
      listOf(
        "black-walnut" to Length.ZERO,
        "hard-maple" to inch(5, 3, 8),
        "black-walnut" to inch(5, 5, 8),
      ),
      across.sortedBy { it.second.nanometres },
    )
  }

  @Test
  fun exampleH_halvesAreAnExactMirrorAboutTheSeam() {
    val r = built(Examples.exampleH)
    val pieces = layoutOf(run(r), r.actual).pieces.sortedBy { p -> p.polygon.minOf { it.y } }
    val (left, seam, right) = pieces
    assertEquals(left.sourceStrip, right.sourceStrip)
    val l = checkNotNull(left.face)
    val rf = checkNotNull(right.face)
    // Both are drawn at the cut's centre line, the blank's 7/8", in the same strip.
    assertEquals(l, rf)
    assertEquals(nm(inch(0, 7, 8)), l.depth, 1.0)
    assertEquals(false, l.heartUp)
    assertEquals(true, checkNotNull(seam.face).heartUp)
    // The left half lies as milled; the right is reflected across the board about the seam,
    // 5-1/2 from the finished edge: its across-the-board offsets sum to twice that.
    assertEquals(1.0, left.transform.d)
    assertEquals(-1.0, right.transform.d)
    assertEquals(nm(inch(11)), left.transform.ty + right.transform.ty, 1.0)
  }

  @Test
  fun exampleH_failsTooThickAndTooWide() {
    val h = Examples.exampleH
    // T = 7/8: B = 2 × 15/16 + 1/16 + 1/16 = 2, over the 1-3/4 of 8/4.
    val thick = failed(h.with(thickness = inch(0, 7, 8)))
    assertEquals(CompileError.BookmatchBlankTooThick(inch(0, 7, 8), inch(2), inch(1, 3, 4)), thick)
    assertEquals(
      """A bookmatched board 7/8" thick needs a blank 2" thick; your thickest stock is 1-3/4".""",
      thick.message(Examples.fmt),
    )
    // W = 14: h = (14 + 1/4 − 1/4) / 2 = 7, over the 6" resaw height.
    val wide = failed(h.with(width = inch(14)))
    assertEquals(CompileError.ResawTooTall(inch(7), inch(6)), wide)
    assertEquals(
      "Each half would be 7\" wide; your bandsaw resaws up to 6\".",
      wide.message(Examples.fmt),
    )
  }

  @Test
  fun exampleJ_halfInchBookmatch() {
    val j = Examples.exampleJ
    val r = built(j)
    val recipe = r.recipe
    assertEquals(j.finished, r.actual)
    assertEquals(listOf(WoodRole("Wood", RoleKind.MAIN)), r.roles)
    // h = (10 + 1/4) / 2 = 5-1/8; B = 2 × 9/16 + 1/16 + 2 × 1/32 = 1-1/4, from 6/4 (1-5/16).
    val blank = recipe.mill().parts.single()
    assertEquals("american-cherry", blank.speciesId)
    assertEquals(1, blank.count)
    assertEquals(inch(5, 1, 8), blank.width)
    assertEquals(inch(1, 1, 4), blank.height)
    assertEquals(inch(18), blank.length)
    val cut = cutListOf(recipe, ShopProfile()).single()
    assertEquals(Nominal.SIX_QUARTER, cut.stock)
    assertEquals(inch(1, 1, 4), cut.fromThickness)

    val resaw = recipe.stepsOf<Step.Resaw>().single()
    // (1-1/4 − 1/16) / 2 = 19/32, planed 1/32 to 9/16.
    assertEquals(inch(0, 19, 32), resaw.sawnHalf(inch(1, 1, 4)))
    for (half in resaw.names) assertEquals(inch(0, 9, 16), r.thickness(half))
    val book = r.book()
    assertEquals(listOf(resaw.names[1], resaw.names[0]), book.placements.map { it.assembly })
    assertRotated180(book.placements[1].transform, "the opened top half")
    assertEquals(inch(10, 1, 4), r.panelWidth("1"))
    val flatten = recipe.flatten("1")
    assertEquals(inch(0, 1, 2), flatten.to)
    assertEquals(inch(0, 1, 16), flatten.allowance)
    val trim = recipe.stepsOf<Step.Trim>().single()
    assertEquals(Rect2(nm(inch(0, 1, 8)), 0.0, nm(inch(10, 1, 8)), nm(inch(0, 1, 2))), trim.keep)

    // 7/16 is under the face-grain range.
    val thin = failed(j.with(thickness = inch(0, 7, 16)))
    assertEquals(CompileError.OutOfRange("thickness", inch(0, 1, 2), inch(3)), thin)
    assertEquals(
      "The thickness must be between 1/2\" and 3\".",
      thin.message(Examples.fmt),
    )
  }

  @Test
  fun tooThickFails() {
    assertIs<CompileError.BookmatchBlankTooThick>(
      failed(Examples.exampleH.with(thickness = inch(0, 7, 8))),
    )
  }

  @Test
  fun tooWideForResawFails() {
    assertIs<CompileError.ResawTooTall>(failed(Examples.exampleH.with(width = inch(14))))
    // At 12" the half is (12 + 1/4 − 1/4) / 2 = 6", exactly the resaw height, and the 12-1/4"
    // panel still fits the 13" planer.
    val atCapacity = built(Examples.exampleH.with(width = inch(12)))
    assertEquals(inch(6), atCapacity.recipe.mill().parts.first().width)
    // A 64th wider and the half is 6-1/64", over it.
    assertEquals(
      CompileError.ResawTooTall(inch(6, 1, 64), inch(6)),
      failed(Examples.exampleH.with(width = inch(12, 1, 64))),
    )
  }

  @Test
  fun messagesShowSizesFinerThanThePrecision() {
    // A sixteenth-inch formatter would call the 6-1/64" half 6", the bandsaw's own height.
    assertEquals(
      "Each half would be 6-1/64\" wide; your bandsaw resaws up to 6\".",
      failed(Examples.exampleH.with(width = inch(12, 1, 64))).message(Examples.fmt),
    )
    // T = 53/64: B = 2 × 57/64 + 1/16 + 1/16 = 1-29/32.
    assertEquals(
      """A bookmatched board 53/64" thick needs a blank 1-29/32" thick; """ +
        """your thickest stock is 1-3/4".""",
      failed(Examples.exampleH.with(thickness = inch(0, 53, 64))).message(Examples.fmt),
    )
  }

  @Test
  fun halfTooWideForTheFlatteningToolSaysWhatABookmatchCanChange() {
    assertEquals(
      "Each half would be 5-1/2\" wide, more than your flattening tool's 4\"; use a narrower " +
        "board or a wider tool.",
      failed(Examples.exampleH, ShopProfile(planerMaxWidth = inch(4))).message(Examples.fmt),
    )
  }

  @Test
  fun noBandsawFailsWithReason() {
    val error = failed(Examples.exampleH, ShopProfile(resawMaxHeight = null))
    assertEquals(CompileError.NoBandsaw, error)
    assertEquals("Bookmatching needs a bandsaw; add one in Shop.", error.message(Examples.fmt))
  }

  @Test
  fun seamOutOfRangeFails() {
    for (width in listOf(inch(0, 1, 16), inch(1, 1, 16))) {
      val d =
        Examples.exampleH.copy(
          pattern =
            PatternSpec.Bookmatch(
              "black-walnut",
              Strip(
                "hard-maple",
                width,
              ),
            ),
        )
      val error = failed(d)
      assertEquals(CompileError.OutOfRange("seamWidth", inch(0, 1, 8), inch(1)), error)
      assertEquals(
        "The seam width must be between 1/8\" and 1\".",
        error.message(Examples.fmt),
      )
    }
    for (width in listOf(inch(0, 1, 8), inch(1))) {
      val d =
        Examples.exampleH.copy(
          pattern =
            PatternSpec.Bookmatch(
              "black-walnut",
              Strip(
                "hard-maple",
                width,
              ),
            ),
        )
      built(d)
    }
  }

  @Test
  fun bookmatchIsFaceGrainOnly() {
    for (mode in listOf(GrainMode.EDGE_GRAIN, GrainMode.END_GRAIN)) {
      val d = Examples.exampleH.copy(grainMode = mode)
      assertEquals(CompileError.PatternNotAllowedInGrain(mode), failed(d))
    }
  }

  @Test
  fun oddWidthRoundsHalvesUpAndTrimsEvenly() {
    val d =
      Examples.exampleH
        .copy(pattern = PatternSpec.Bookmatch("black-walnut"))
        .with(
          width = inch(11, 1, 64),
        )
    val r = built(d)
    // (11-1/64 + 1/4) / 2 = 5-81/128, rounded up to 5-41/64.
    val blank = r.recipe.mill().parts.single()
    assertEquals(inch(5, 41, 64), blank.width)
    val panel = r.panelWidth("1")
    assertEquals(inch(11, 9, 32), panel)
    val keep = r.recipe.stepsOf<Step.Trim>().single().keep
    val first = keep.x0
    val second = nm(panel) - keep.x1
    // 17/64 comes off in all, split evenly to the nanometre.
    assertEquals(nm(inch(0, 17, 64)), first + second, 1.0)
    assertTrue(abs(first - second) <= Length.NM_PER_INCH / 128.0)
    assertEquals(nm(inch(11, 1, 64)), keep.x1 - keep.x0, 1.0)
    assertEquals(d.finished, r.actual)
    // Both halves are the same.
    val names = r.recipe.stepsOf<Step.Resaw>().single().names
    val widths = names.map { name ->
      run(r).assemblies.getValue(name).parts.single().shape.bounds().let { it.x1 - it.x0 }
    }
    assertEquals(widths[0], widths[1], 1.0)
  }

  @Test
  fun wideBoardIsFlattenedAsHalves() {
    // The 11-1/4 panel is over a 6" planer, so the halves are flattened before they are joined,
    // the seam glued to the top half.
    val narrow = ShopProfile(planerMaxWidth = inch(6))
    val r = built(Examples.exampleH, narrow)
    val recipe = r.recipe
    val split = recipe.stepsOf<Step.Split>().single()
    assertEquals("1", split.panel)
    assertEquals(listOf("1A", "1B"), split.names)
    assertEquals(listOf(listOf(0), listOf(1, 2)), split.groups)
    for (name in split.names) {
      assertEquals(inch(0, 3, 4) + inch(0, 1, 32), recipe.flatten(name).to)
    }
    val join = recipe.glue("board")
    assertEquals(ArrangeRule.PANEL, join.rule)
    assertEquals(split.names, join.placements.map { it.assembly })
    assertEquals("board", recipe.board)
    // The blank's halves go into both sub-panels.
    assertEquals(listOf("1A", "1B"), recipe.mill().parts.first().panelNames)
    assertEquals(Examples.exampleH.finished, r.actual)
    run(r)

    val noSeam = Examples.exampleJ
    val halves = built(noSeam, narrow).recipe.stepsOf<Step.Split>().single()
    assertEquals(listOf(listOf(0), listOf(1)), halves.groups)

    // A half wider than the planer can't be flattened on it at all.
    assertEquals(
      CompileError.HalfTooWideToFlatten(inch(5, 1, 2), inch(4)),
      failed(Examples.exampleH, ShopProfile(planerMaxWidth = inch(4))),
    )
  }

  @Test
  fun splitBookIsResawnThickEnoughToBeJoinedProud() {
    val profile = ShopProfile(planerMaxWidth = inch(6), edgeGrainFlattenAllowance = Length.ZERO)
    val r = built(Examples.exampleH, profile)
    assertEquals(inch(0, 25, 32), r.recipe.flatten("1A").to)
    run(r)
  }

  /** A glue-up's width across as glued, from a run of the recipe up to that glue-up. */
  private fun BuildResult.panelWidth(name: String): Length {
    val glue = recipe.glue(name)
    val upTo = recipe.copy(steps = recipe.steps.take(recipe.steps.indexOf(glue) + 1), board = name)
    val outcome = RecipeEngine.run(upTo, Rect2(0.0, 0.0, 0.0, 0.0))
    val parts = assertIs<RecipeEngine.Result.Ok>(outcome).run.assemblies.getValue(name).parts
    return length(parts.maxOf { it.shape.bounds().x1 } - parts.minOf { it.shape.bounds().x0 })
  }
}
