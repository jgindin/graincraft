package com.gindin.graincraft.core.audit

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.FlatteningMethod
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.patterns.dims
import com.gindin.graincraft.core.patterns.inch
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A board flattened on a drum sander has to go through it. */
class SanderAuditorTest {
  /** A board of 1" strips, glued up 1/4" over [width] so that 1/8" can be trimmed off each side. */
  private fun board(length: Length, width: Length) =
    Examples.a.copy(
      grainMode = GrainMode.END_GRAIN,
      finished = dims(length, width),
      pattern =
        PatternSpec.Stripes(
          List(width.nanometres.div(inch(1).nanometres).toInt()) {
            Strip(if (it % 2 == 0) "black-walnut" else "hard-maple", inch(1))
          },
          inch(1, 1, 2),
        ),
    )

  private fun issues(
    design: BoardDesign,
    sander: Length?,
    method: FlatteningMethod = FlatteningMethod.DRUM_SANDER,
  ): List<Issue> {
    val profile = ShopProfile(drumSanderMaxWidth = sander, endGrainFlattening = method)
    val result = DesignCompiler.compile(design, Woods(emptyList()), profile, Examples.fmt)
    return assertIs<CompileResult.Ok>(result).compiled.issues.filter {
      it.code == IssueCode.TOO_WIDE_FOR_DRUM_SANDER
    }
  }

  @Test
  fun aBoardWiderThanTheSanderIsReportedAtItsGluedWidth() {
    val board = board(inch(18), inch(12))
    // The finished 12" would fit; what goes through is still untrimmed.
    val issue = issues(board, inch(12)).single()
    assertEquals(Severity.WARNING, issue.severity)
    assertEquals("The glued board is too wide for your drum sander.", issue.title)
    assertTrue("12-1/4\"" in issue.detail && "takes 12\"" in issue.detail, issue.detail)
    assertTrue(issues(board, inch(12, 1, 4)).isEmpty())
  }

  @Test
  fun aBoardGoesThroughNarrowSideFirst() {
    assertTrue(issues(board(inch(12), inch(18)), inch(13)).isEmpty())
  }

  @Test
  fun onlyADrumSanderOfAKnownWidthLimitsTheBoard() {
    val board = board(inch(18), inch(12))
    assertTrue(issues(board, null).isEmpty())
    assertTrue(issues(board, inch(10), FlatteningMethod.ROUTER_SLED).isEmpty())
  }

  @Test
  fun aBoardPlanedAsLongGrainIsNotChecked() {
    val edge = board(inch(18), inch(12)).copy(grainMode = GrainMode.EDGE_GRAIN)
    assertTrue(issues(edge, inch(10)).isEmpty())
  }

  @Test
  fun aChevronsStaircaseIsMeasuredAcrossItsColumns() {
    // Rows 16-1/2" wide and 1.7321" deep, stepped at 30°: 16.5·cos 30° + 1.7321·sin 30° = 15.155".
    // Its bounding box is over 17" both ways.
    val issue = issues(Examples.e2, inch(15)).single()
    assertEquals("The glued panel is too wide for your drum sander.", issue.title)
    assertTrue("15-5/32\"" in issue.detail, issue.detail)
    assertTrue(issues(Examples.e2, inch(15, 3, 16)).isEmpty())
  }
}
