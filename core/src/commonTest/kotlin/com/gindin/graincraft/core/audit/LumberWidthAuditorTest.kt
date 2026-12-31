package com.gindin.graincraft.core.audit

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.patterns.dims
import com.gindin.graincraft.core.patterns.inch
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Parts ripped wider than boards are sold. */
class LumberWidthAuditorTest {
  private fun issues(design: BoardDesign, profile: ShopProfile = ShopProfile()): List<Issue> {
    val result = DesignCompiler.compile(design, Woods(emptyList()), profile, Examples.fmt)
    return assertIs<CompileResult.Ok>(result).compiled.issues.filter {
      it.code == IssueCode.WIDER_THAN_LUMBER
    }
  }

  private fun cubes(length: Length, width: Length) =
    Examples.a.copy(
      grainMode = GrainMode.END_GRAIN,
      finished = dims(length, width),
      pattern =
        PatternSpec.TumblingCubes("hard-maple", "black-walnut", "american-cherry", inch(1, 1, 2)),
    )

  /** Rows of [cells] 1" cells, all of one wood but the last. */
  private fun grid(cells: Int) =
    Examples.a.copy(
      grainMode = GrainMode.END_GRAIN,
      finished = dims(inch(12), inch(cells)),
      pattern =
        PatternSpec.PixelGrid(
          columns = cells,
          rows = 12,
          palette = listOf("hard-maple", "black-walnut"),
          cells = List(12) { List(cells) { if (it == cells - 1) 1 else 0 } }.flatten(),
        ),
    )

  @Test
  fun aWideCubesBoardNeedsBlanksWiderThanLumber() {
    // 16 rows of 2-1/4", so a = 1-1/2" and P = 2.598"; n = ceil((24-1/4 + 1.299) / 2.598) = 10.
    // The blank is 10 x 1.5 + 11 x 0.1443 + 0.75 + the 1" remnant, 18.34".
    val issue = issues(cubes(inch(36), inch(24))).single()
    assertEquals(Severity.WARNING, issue.severity)
    assertEquals("The bevel blanks are wider than most lumber.", issue.title)
    assertEquals(listOf("black-walnut", "american-cherry"), issue.speciesIds)
    assertTrue("18-11/32\"" in issue.detail && "narrower blanks" in issue.detail, issue.detail)
  }

  @Test
  fun anOrdinaryCubesBoardIsFine() {
    assertEquals(emptyList(), issues(cubes(inch(18), inch(12))))
  }

  // A strip is split with its panel, so only a shop that takes wide panels has wide strips.
  private val wideShop = ShopProfile(planerMaxWidth = inch(24), crosscutMaxWidth = inch(24))

  @Test
  fun aMergedStripWiderThanLumberIsReported() {
    val issue = issues(grid(20), wideShop).single()
    assertEquals("A strip is wider than most lumber.", issue.title)
    assertEquals(listOf("hard-maple"), issue.speciesIds)
    // Nineteen cells and the 1/8" trimmed off the board's side.
    assertTrue("19-1/8\"" in issue.detail && "Glue it up" in issue.detail, issue.detail)
    assertEquals(emptyList(), issues(grid(20)))
  }

  @Test
  fun aStripIsReportedFromTwelveInchesUp() {
    assertEquals(emptyList(), issues(grid(12), wideShop))
    assertEquals(1, issues(grid(13), wideShop).size)
  }
}
