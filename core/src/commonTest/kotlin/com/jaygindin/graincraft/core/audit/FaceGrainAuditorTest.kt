package com.jaygindin.graincraft.core.audit

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.patterns.build
import com.jaygindin.graincraft.core.patterns.run
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.units.sum
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FaceGrainAuditorTest {
  private val woods = Woods(emptyList())
  private val formatter = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)
  private val faceGrainCodes =
    setOf(IssueCode.FACE_GRAIN_WIDE_BOARD, IssueCode.FACE_GRAIN_KNIFE_MARKS)

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun audit(
    mode: GrainMode,
    pattern: PatternSpec,
    width: Length,
    profile: ShopProfile = ShopProfile(),
    thickness: Length = inch(1, 1, 2),
  ): List<Issue> {
    val result = build(mode, Dimensions(inch(12), width, thickness), pattern, profile)
    return audit(mode, result.actual, run(result), woods, formatter)
  }

  /** Stripes exactly as wide as the board, so no strip is scaled. */
  private fun stripes(vararg strips: Pair<String, Length>) =
    PatternSpec.Stripes(strips.map { Strip(it.first, it.second) }, inch(1))

  private fun faceStripes(vararg strips: Pair<String, Length>): List<Issue> =
    audit(GrainMode.FACE_GRAIN, stripes(*strips), strips.map { it.second }.sum())

  private fun List<Issue>.wide() = filter { it.code == IssueCode.FACE_GRAIN_WIDE_BOARD }

  @Test
  fun wideBoardWarnsOverSixInches() {
    val issue =
      faceStripes("black-walnut" to inch(6, 1, 4), "hard-maple" to inch(4)).wide().single()
    assertEquals(Severity.WARNING, issue.severity)
    assertEquals("Wide face-grain boards cup.", issue.title)
    assertEquals(
      "Black Walnut at 6-1/4\" is over 6\"; rip it and glue it back with the rings alternating, " +
        "or use narrower boards.",
      issue.detail,
    )
    assertEquals(listOf("black-walnut"), issue.speciesIds)
    assertEquals(listOf(0), issue.stripIndices)
    assertEquals(
      emptyList(),
      faceStripes("black-walnut" to inch(6), "hard-maple" to inch(4)).wide(),
    )
  }

  @Test
  fun aWidthJustOverSixInchesIsNotRoundedDownToSix() {
    val issue = faceStripes("hard-maple" to inch(6, 1, 64)).wide().single()
    assertTrue(issue.detail.startsWith("Hard Maple at 6-1/64\" is over 6\";"), issue.detail)
  }

  @Test
  fun boardsAlikeShareOneWarning() {
    val issues =
      faceStripes(
          "hard-maple" to inch(6, 1, 4),
          "black-walnut" to inch(7),
          "hard-maple" to inch(6, 1, 4),
        )
        .wide()
    assertEquals(listOf(listOf(0, 2), listOf(1)), issues.map { it.stripIndices })
  }

  @Test
  fun edgeTrimDoesNotCount() {
    val pattern = stripes("black-walnut" to inch(6), "hard-maple" to inch(5))
    val profile = ShopProfile()
    val result =
      build(GrainMode.FACE_GRAIN, Dimensions(inch(12), inch(11), inch(1, 1, 2)), pattern, profile)
    val milled = result.recipe.steps.filterIsInstance<Step.Mill>().flatMap { it.parts }
    assertTrue(milled.any { it.width == inch(6, 1, 8) }, "$milled")
    assertEquals(emptyList(), audit(GrainMode.FACE_GRAIN, pattern, inch(11)).wide())
  }

  @Test
  fun bookmatchHalvesNeverWarn() {
    // Each half shows 6-7/8" beside the 1/4" seam, resawn on a saw tall enough for it.
    val pattern = PatternSpec.Bookmatch("black-walnut", Strip("hard-maple", inch(0, 1, 4)))
    val profile = ShopProfile(resawMaxHeight = inch(12))
    val issues = audit(GrainMode.FACE_GRAIN, pattern, inch(14), profile, inch(0, 3, 4))
    assertEquals(emptyList(), issues.wide())
  }

  @Test
  fun knifeMarksOnEveryFaceGrainBoard() {
    val boards =
      listOf(
        faceStripes("black-walnut" to inch(3), "hard-maple" to inch(5)),
        audit(
          GrainMode.FACE_GRAIN,
          PatternSpec.Bookmatch("american-cherry"),
          inch(10),
          thickness = inch(0, 3, 4),
        ),
      )
    for (issues in boards) {
      val issue = issues.single { it.code == IssueCode.FACE_GRAIN_KNIFE_MARKS }
      assertEquals(Severity.INFO, issue.severity)
      assertEquals("Face grain shows knife marks sooner than edge or end grain.", issue.title)
      assertEquals("It suits serving and light cutting best.", issue.detail)
    }
  }

  @Test
  fun noFaceGrainIssuesOnEdgeOrEndGrain() {
    for (mode in listOf(GrainMode.EDGE_GRAIN, GrainMode.END_GRAIN)) {
      val issues = audit(mode, stripes("hard-maple" to inch(8)), inch(8))
      assertTrue(issues.none { it.code in faceGrainCodes }, "$mode: $issues")
    }
  }
}
