package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.audit.IssueCode
import com.jaygindin.graincraft.core.audit.Severity
import com.jaygindin.graincraft.core.audit.audit
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.convertPattern
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.sum
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Worked example H, the generator's streams through the build, and the chaotic pattern's bounds.
 */
class ChaoticBuilderTest {
  private val end = GrainMode.END_GRAIN
  private val sixteenth = inch(0, 1, 16)
  private val h = Examples.h.pattern as PatternSpec.Chaotic
  private val hResult: BuildResult
    get() = build(Examples.h.grainMode, Examples.h.finished, h)

  /** W1 = W + 2e + 2 · maxShift, with the default 1/8" side trim. */
  private val w1 = inch(14, 1, 4)

  private fun isSixteenths(l: Length) = l.nanometres % sixteenth.nanometres == 0L

  @Test
  fun exampleH_fit() {
    val r = hResult
    assertEquals(Examples.h.finished, r.actual)
    assertTrue(r.notes.isEmpty())
    assertEquals(View.END_GRAIN_FACE, r.recipe.view)
    assertEquals(List(3) { WoodRole("Wood ${it + 1}", RoleKind.MAIN) }, r.roles)
    val recipe = r.recipe
    // W1 = 12 + 2 × 1/8 + 2 × 1 = 14-1/4, the panel's whole width.
    assertEquals(w1, recipe.panelStrips("1").map { it.width }.sum())
    // N = 12 / 1-1/2 = 8 rows; L1 = 8 × (1-5/8 + 1/8) + 2 = 16, over the 12" minimum.
    val crosscuts = recipe.stepsOf<Step.Crosscut>()
    assertEquals(listOf("1A", "1B"), crosscuts.map { it.from })
    assertTrue(crosscuts.all { it.count == 8 && it.depth == inch(1, 1, 2) })
    assertTrue(recipe.mill().parts.all { it.length == inch(16) && it.height == inch(1, 9, 16) })
    assertEquals(ArrangeRule.RANDOM_FLIPS_AND_SHIFTS, recipe.glue(recipe.board).rule)
    assertEquals(Step.Trim(BOARD, finishedRect(r), ends = false), recipe.steps.last())
  }

  @Test
  fun exampleH_stripsCoverW1InSixteenthsWithNoNeighboursAlike() {
    val strips = chaoticStrips(h, w1)
    assertEquals(w1, strips.map { it.width }.sum())
    assertTrue(strips.all { isSixteenths(it.width) }, "$strips")
    // Only the last strip can be outside the range, when the remainder is merged into it.
    assertTrue(
      strips.dropLast(1).all { it.width in inch(0, 1, 2)..inch(1, 1, 2) },
      "$strips",
    )
    assertTrue(strips.last().width >= inch(0, 1, 2))
    assertTrue(strips.zipWithNext().all { (a, b) -> a.species != b.species }, "$strips")
    assertTrue(strips.all { it.species in h.species.indices })
  }

  @Test
  fun exampleH_rowsShiftWithinTheMaximumInSixteenths() {
    val rows = chaoticRows(h, 8)
    val most = inch(1)
    assertTrue(
      rows.all { it.shift in Length.ZERO - most..most && isSixteenths(it.shift) },
      "$rows",
    )
  }

  @Test
  fun exampleH_recordedStripsAndRows() {
    assertEquals(
      Examples.hStrips,
      chaoticStrips(h, w1).map { it.species to (it.width.nanometres / sixteenth.nanometres) },
    )
    assertEquals(
      Examples.hRows,
      chaoticRows(h, 8).map { it.flipped to (it.shift.nanometres / sixteenth.nanometres) },
    )
  }

  @Test
  fun exampleH_panelIsTheStripsLeftToRight() {
    val recipe = hResult.recipe
    val strips = recipe.panelStrips("1")
    val expected = chaoticStrips(h, w1)
    assertEquals(expected.map { h.species[it.species] }, strips.map { it.speciesId })
    assertEquals(expected.map { it.width }, strips.map { it.width })
    assertEquals(expected.map { it.species }, strips.map { it.woodRole })
    assertEquals(expected.indices.toList(), strips.map { it.seedIndex })
    assertTrue(strips.all { it.role == StripRole.PLAIN })
  }

  @Test
  fun exampleH_eachRowIsCentredThenTurnedAndShiftedAsAWhole() {
    val r = hResult
    val run = run(r)
    val rows = run.rows(r.actual.length)
    val draws = chaoticRows(h, 8)
    assertEquals(8, rows.size)
    // The trim takes e + maxShift = 1-1/8 from each side before any shift.
    val y0 = Length.ZERO - inch(1, 1, 8)
    rows.zip(draws).forEachIndexed { j, (row, draw) ->
      assertEquals(
        listOf("1A/$j", "1B/$j").let { if (draw.flipped) it.reversed() else it },
        row.assemblies,
        "row $j",
      )
      for (p in row.placements) {
        val t = p.transform
        val start = inch(1, 1, 2) * j
        if (draw.flipped) {
          assertEquals(listOf(0.0, -1.0, -1.0, 0.0), listOf(t.a, t.b, t.c, t.d), "row $j")
          assertEquals((start + inch(1, 1, 2)).nm, t.tx, "row $j")
          assertEquals((y0 + draw.shift + w1).nm, t.ty, "row $j")
        } else {
          assertEquals(listOf(0.0, 1.0, 1.0, 0.0), listOf(t.a, t.b, t.c, t.d), "row $j")
          assertEquals(start.nm, t.tx, "row $j")
          assertEquals((y0 + draw.shift).nm, t.ty, "row $j")
        }
      }
    }
  }

  @Test
  fun lastStripUnderTheMinimumMergesIntoItsNeighbourEvenPastTheMaximum() {
    // Seed 0's fifteenth strip is drawn where only 7/16 remains, so that 7/16 joins the
    // fourteenth strip's 1-5/16, which becomes 1-3/4.
    val strips = chaoticStrips(h.copy(seed = 0), w1)
    assertEquals(14, strips.size)
    assertEquals(inch(1, 3, 4), strips.last().width)
    assertEquals(w1, strips.map { it.width }.sum())
    // Example H's own last strip is the thirteenth, drawn 9/16, with the fourteenth's 3/16
    // remainder merged in; a board 1" wider keeps the 9/16 and adds strips after it.
    val hStrips = chaoticStrips(h, w1)
    assertEquals(13, hStrips.size)
    assertEquals(inch(0, 3, 4), hStrips.last().width)
    assertEquals(
      chaoticStrips(h, w1 + inch(1)).take(13).dropLast(1),
      hStrips.dropLast(1),
    )
    assertEquals(inch(0, 9, 16), chaoticStrips(h, w1 + inch(1))[12].width)
  }

  @Test
  fun lastStripTakesTheRemainder() {
    // Thirteen inches: strip 13 is drawn at least 1/2" but only 1-3/16 is left to cover.
    val strips = chaoticStrips(h, w1 + inch(1))
    assertEquals(14, strips.size)
    assertEquals(inch(1, 3, 16), strips.last().width)
    assertEquals(w1 + inch(1), strips.map { it.width }.sum())
  }

  @Test
  fun resizingKeepsExistingStripsAndRows() {
    val wide = Examples.h.finished.copy(width = inch(13))
    val narrow = build(end, Examples.h.finished, h).recipe.panelStrips("1")
    val widened = build(end, wide, h).recipe.panelStrips("1")
    // Only the last strip (into which strip 13 was merged) changes; the new W1 adds one more.
    val kept = narrow.size - 1
    assertEquals(
      narrow.take(kept).map { it.speciesId to it.width },
      widened.take(kept).map { it.speciesId to it.width },
    )
    assertEquals(narrow.size + 1, widened.size)
    // The rows are drawn by index alone, so a wider or a longer board keeps every existing draw.
    assertEquals(rowDraws(build(end, Examples.h.finished, h)), rowDraws(build(end, wide, h)))
    val longer = rowDraws(build(end, Examples.h.finished.copy(length = inch(15)), h))
    assertEquals(10, longer.size)
    assertEquals(rowDraws(build(end, Examples.h.finished, h)), longer.take(8))
  }

  /**
   * Each row's turn and shift as the board glue-up places it: a turned row's offset across counts
   * from the far side of the panel, whose width W1 changes with the board's.
   */
  private fun rowDraws(r: BuildResult): List<ChaosRow> {
    val w1 = r.recipe.panelStrips("1").map { it.width }.sum()
    val centred = Length.ZERO - inch(1, 1, 8)
    return r.recipe
      .glue(r.recipe.board)
      .placements
      .distinctBy { it.transform }
      .map {
        val turned = it.transform.b < 0
        val ty = if (turned) it.transform.ty - w1.nm else it.transform.ty
        ChaosRow(turned, Length(ty.toLong()) - centred)
      }
  }

  @Test
  fun aDifferentSeedGivesADifferentBoard() {
    assertTrue(chaoticStrips(h, w1) != chaoticStrips(h.copy(seed = 43), w1))
    assertTrue(chaoticRows(h, 8) != chaoticRows(h.copy(seed = 43), 8))
  }

  @Test
  fun edgeSliverInfo() {
    val r = hResult
    val issues = audit(end, r.actual, run(r), Woods(emptyList()), Examples.fmt)
    val sliver = issues.single { it.code == IssueCode.EDGE_SLIVER }
    assertEquals(Severity.INFO, sliver.severity)
    // Rows 2, 5, 6 and 7 show 3/16, 3/16, 1/8 and 1/8 at an edge; rows 3 and 4 show exactly 1/4.
    assertTrue(sliver.detail.startsWith("In rows 2, 5, 6 and 7, "), sliver.detail)
    assertTrue(issues.none { it.code == IssueCode.STRIP_TOO_THIN }, "$issues")
    // Unshifted rows lose only the 1/8" trim from strips of at least 1/2".
    val still = build(end, r.actual, h.copy(maxShift = Length.ZERO))
    val none = audit(end, still.actual, run(still), Woods(emptyList()), Examples.fmt)
    assertTrue(none.none { it.code == IssueCode.EDGE_SLIVER }, "$none")
  }

  @Test
  fun aSliverAtATrimmedSideIsReportedOnceAsAnEdgeSliver() {
    // Example A's checkerboard as a chaotic board at 24 × 20 leaves 1/16" of strips 21 and 22 at
    // the sides; that is the trim's remnant of a shifted row, not a thin strip.
    val chaotic = convertPattern(Examples.a.pattern, PatternKind.CHAOTIC)
    val r = build(end, dims(inch(24), inch(20)), chaotic)
    val issues = audit(end, r.actual, run(r), Woods(emptyList()), Examples.fmt)
    assertTrue(issues.none { it.code == IssueCode.STRIP_TOO_THIN }, "$issues")
    val sliver = issues.single { it.code == IssueCode.EDGE_SLIVER }
    assertTrue(sliver.detail.startsWith("In rows 3, 15 and 16, "), sliver.detail)
  }

  @Test
  fun aSingleSliverRowIsNamedAlone() {
    // One 6" row, on a saw that cuts that deep: seed 5 shows 3/16 of a strip at one edge, seed 1
    // at least 5/16 at both.
    val one = Examples.h.finished.copy(length = inch(6))
    val deep = ShopProfile(maxCutDepth = inch(6))
    fun slivers(seed: Long): List<String> {
      val r = build(end, one, h.copy(rowHeight = inch(6), seed = seed), deep)
      return audit(end, r.actual, run(r), Woods(emptyList()), Examples.fmt)
        .filter { it.code == IssueCode.EDGE_SLIVER }
        .map { it.detail }
    }
    assertTrue(slivers(5).single().startsWith("In row 1, "), "${slivers(5)}")
    assertEquals(emptyList(), slivers(1))
  }

  @Test
  fun panelIsRaisedToTheMinimumPanelLength() {
    // Four rows: 4 × 1-3/4 + 2 = 9, raised to 12.
    val r = build(end, Examples.h.finished.copy(length = inch(6)), h)
    assertTrue(r.recipe.mill().parts.all { it.length == inch(12) })
    val longer = ShopProfile(minPanelLength = inch(20))
    assertTrue(
      build(end, Examples.h.finished, h, longer).recipe.mill().parts.all { it.length == inch(20) },
    )
  }

  @Test
  fun rowsDeeperThanTheSawCutsFail() {
    val shallow = ShopProfile(maxCutDepth = inch(1, 1, 4))
    assertEquals(
      CompileError.CutTooDeep("crosscutting panel 1A into slices", inch(1, 1, 2), inch(1, 1, 4)),
      (outcome(end, Examples.h.finished, h, shallow) as BuildOutcome.Failed).error,
    )
  }

  @Test
  fun bounds() {
    val size = Examples.h.finished
    assertEquals(
      CompileError.PatternNotAllowedInGrain(GrainMode.EDGE_GRAIN),
      buildError(GrainMode.EDGE_GRAIN, size, h),
    )
    val species = CompileError.SpeciesCount(2, 4)
    assertEquals(species, buildError(end, size, h.copy(species = listOf("a"))))
    assertEquals(species, buildError(end, size, h.copy(species = List(5) { "s$it" })))
    build(end, size, h.copy(species = listOf("a", "b")))
    build(end, size, h.copy(species = listOf("a", "b", "c", "d")))
    val width = CompileError.OutOfRange("minWidth", inch(0, 1, 4), inch(2))
    assertEquals(width, buildError(end, size, h.copy(minWidth = inch(0, 3, 16))))
    assertEquals(
      CompileError.NonPositiveDimension("minWidth"),
      buildError(end, size, h.copy(minWidth = Length.ZERO)),
    )
    assertEquals(
      CompileError.OutOfRange("maxWidth", inch(0, 1, 4), inch(2)),
      buildError(end, size, h.copy(maxWidth = inch(2, 1, 16))),
    )
    build(end, size, h.copy(minWidth = inch(0, 1, 4), maxWidth = inch(2)))
    build(end, size, h.copy(minWidth = inch(1), maxWidth = inch(1)))
    assertEquals(
      CompileError.WidthRangeEmpty(inch(1, 1, 16), inch(1)),
      buildError(end, size, h.copy(minWidth = inch(1, 1, 16), maxWidth = inch(1))),
    )
    // No whole sixteenth lies between 0.3" and 0.31".
    val odd = h.copy(minWidth = Length(7_620_000), maxWidth = Length(7_874_000))
    assertEquals(
      CompileError.WidthRangeEmpty(odd.minWidth, odd.maxWidth),
      buildError(end, size, odd),
    )
    val shift = CompileError.OutOfRange("maxShift", Length.ZERO, inch(2))
    assertEquals(shift, buildError(end, size, h.copy(maxShift = inch(2, 1, 16))))
    assertEquals(shift, buildError(end, size, h.copy(maxShift = Length.ZERO - sixteenth)))
    build(end, size, h.copy(maxShift = inch(2)))
    assertEquals(
      CompileError.OutOfRange("rowHeight", inch(0, 1, 4), inch(36)),
      buildError(end, size, h.copy(rowHeight = inch(0, 1, 8))),
    )
  }

  @Test
  fun aShiftThatIsNotASixteenthIsRoundedDownToOne() {
    val odd = h.copy(maxShift = inch(1) + Length(1))
    assertEquals(chaoticRows(h, 8), chaoticRows(odd, 8))
  }

  @Test
  fun aRepeatedSpeciesEntryIsARoleOfItsOwn() {
    val repeated = h.copy(species = listOf("a", "b", "a"))
    val r = build(end, Examples.h.finished, repeated)
    assertEquals(3, r.roles.size)
    assertEquals(
      chaoticStrips(repeated, w1).map { it.species },
      r.recipe.panelStrips("1").map { it.woodRole },
    )
  }
}
