package com.jaygindin.graincraft.core.audit

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Polygon
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.patterns.build
import com.jaygindin.graincraft.core.patterns.nm
import com.jaygindin.graincraft.core.patterns.run
import com.jaygindin.graincraft.core.recipe.Assembly
import com.jaygindin.graincraft.core.recipe.Part
import com.jaygindin.graincraft.core.recipe.Recipe
import com.jaygindin.graincraft.core.recipe.RecipeEngine
import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.SourceStrip
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.units.sum
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WoodAuditorTest {
  private val woods = Woods(emptyList())
  private val formatter = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  /**
   * A striped board of `strips` across its width (at least the 4" minimum, the strips scaled up to
   * it), built by its recipe and audited at `thickness`.
   */
  private fun audit(
    mode: GrainMode,
    vararg strips: Pair<String, Length>,
    thickness: Length = inch(1, 1, 2),
  ): List<Issue> {
    val width = maxOf(strips.map { it.second }.sum(), inch(4))
    val pattern = PatternSpec.Stripes(strips.map { Strip(it.first, it.second) }, inch(1))
    val result = build(mode, Dimensions(inch(12), width, thickness), pattern)
    return audit(mode, result.actual, run(result), woods, formatter)
  }

  private fun brick(mortar: Length): List<Issue> {
    val pattern = PatternSpec.Brick("hard-maple", "black-walnut", inch(3), inch(1, 1, 2), mortar)
    val result = build(GrainMode.END_GRAIN, Dimensions(inch(12), inch(8), inch(1, 1, 2)), pattern)
    return audit(GrainMode.END_GRAIN, result.actual, run(result), woods, formatter)
  }

  private fun List<Issue>.codes() = map { it.code }

  @Test
  fun redOakEndGrainIsAvoid() {
    val issues = audit(GrainMode.END_GRAIN, "red-oak" to inch(2))
    val issue = issues.single { it.code == IssueCode.SPECIES_NOT_SUITABLE }
    assertEquals(Severity.AVOID, issue.severity)
    assertEquals(listOf("red-oak"), issue.speciesIds)
    val reasons = woods.byId("red-oak")!!.suitability.endGrain.reasons
    assertEquals(reasons.joinToString(" "), issue.detail)
  }

  @Test
  fun faceGrainUsesEdgeGrainRating() {
    val issues = audit(GrainMode.FACE_GRAIN, "eastern-white-pine" to inch(2))
    val issue = issues.single { it.code == IssueCode.SPECIES_NOT_SUITABLE }
    assertEquals(Severity.AVOID, issue.severity)
    assertEquals("Eastern White Pine is not suited to a face-grain board.", issue.title)
    val reasons = woods.byId("eastern-white-pine")!!.suitability.edgeGrain.reasons
    assertEquals(reasons.joinToString(" "), issue.detail)
    // Red oak is avoid in end grain but only a caution in edge grain, and so in face grain.
    val oak = audit(GrainMode.FACE_GRAIN, "red-oak" to inch(2))
    assertEquals(
      "Red Oak needs care in a face-grain board.",
      oak.single { it.code == IssueCode.SPECIES_CAUTION }.title,
    )
    assertTrue(oak.none { it.code == IssueCode.SPECIES_NOT_SUITABLE })
  }

  @Test
  fun redOakEdgeGrainIsWarning() {
    val issues = audit(GrainMode.EDGE_GRAIN, "red-oak" to inch(2))
    val issue = issues.single { it.code == IssueCode.SPECIES_CAUTION }
    assertEquals(Severity.WARNING, issue.severity)
  }

  @Test
  fun oneSpeciesIssuePerSpecies() {
    val issues =
      audit(
        GrainMode.END_GRAIN,
        "red-oak" to inch(2),
        "hard-maple" to inch(2),
        "red-oak" to inch(2),
      )
    assertEquals(1, issues.count { it.code == IssueCode.SPECIES_NOT_SUITABLE })
  }

  @Test
  fun mapleAndWalnutAreClean() {
    val issues = audit(GrainMode.END_GRAIN, "hard-maple" to inch(2), "black-walnut" to inch(2))
    assertEquals(emptyList(), issues)
  }

  @Test
  fun bloodwoodAndCherryHaveJankaSpread() {
    val issue =
      audit(GrainMode.EDGE_GRAIN, "bloodwood" to inch(2), "american-cherry" to inch(2)).single {
        it.code == IssueCode.JANKA_SPREAD
      }
    assertEquals(Severity.WARNING, issue.severity)
    assertEquals(setOf("bloodwood", "american-cherry"), issue.speciesIds.toSet())
  }

  @Test
  fun oilySpeciesIsInfo() {
    val issue =
      audit(GrainMode.EDGE_GRAIN, "teak" to inch(2), "hard-maple" to inch(2)).single {
        it.code == IssueCode.OILY_SPECIES
      }
    assertEquals(Severity.INFO, issue.severity)
    assertEquals(listOf("teak"), issue.speciesIds)
  }

  @Test
  fun colourBleedNeedsLighterNeighbourInBoard() {
    val bleed =
      audit(GrainMode.EDGE_GRAIN, "african-padauk" to inch(2), "hard-maple" to inch(2)).single {
        it.code == IssueCode.COLOR_BLEED
      }
    assertEquals(Severity.INFO, bleed.severity)
    assertTrue("african-padauk" in bleed.speciesIds && "hard-maple" in bleed.speciesIds)
    val none = audit(GrainMode.EDGE_GRAIN, "african-padauk" to inch(2), "wenge" to inch(2))
    assertTrue(IssueCode.COLOR_BLEED !in none.codes())
  }

  @Test
  fun thinStripNamesItsIndex() {
    val issue =
      audit(
          GrainMode.EDGE_GRAIN,
          "hard-maple" to inch(1, 1, 2),
          "black-walnut" to inch(0, 1, 16),
          "hard-maple" to inch(1, 1, 2),
          "hard-maple" to inch(1),
        )
        .single { it.code == IssueCode.STRIP_TOO_THIN }
    assertEquals(Severity.WARNING, issue.severity)
    assertEquals(listOf(1), issue.stripIndices)
    assertEquals(listOf("black-walnut"), issue.speciesIds)
    assertEquals(
      "The narrowest strip is 1/16\", under 1/8\". Thin strips are fragile and hard to glue.",
      issue.detail,
    )
  }

  @Test
  fun thinStripIndicesAreSourceStripIds() {
    // The 2-1/8" outer strip is laminated from two boards, strips 0 and 1, so the thin one is 2.
    val issue =
      audit(
          GrainMode.EDGE_GRAIN,
          "hard-maple" to inch(2),
          "black-walnut" to inch(0, 1, 16),
          "hard-maple" to inch(2),
        )
        .single { it.code == IssueCode.STRIP_TOO_THIN }
    assertEquals(listOf(2), issue.stripIndices)
  }

  @Test
  fun thinEndGrainStripIsReportedOncePerStrip() {
    val issue =
      audit(
          GrainMode.END_GRAIN,
          "hard-maple" to inch(2),
          "black-walnut" to inch(0, 1, 16),
          "hard-maple" to inch(2),
        )
        .single { it.code == IssueCode.STRIP_TOO_THIN }
    // Every row shows a slice of strip 1, and it is named once.
    assertEquals(listOf(1), issue.stripIndices)
  }

  @Test
  fun thinMortarIsReportedAsLines() {
    val issue = brick(inch(0, 1, 16)).single { it.code == IssueCode.STRIP_TOO_THIN }
    assertEquals("The mortar lines are very thin.", issue.title)
    assertEquals(listOf("black-walnut"), issue.speciesIds)
    assertTrue(issue.detail.startsWith("A mortar line is 1/16\""), issue.detail)
    assertTrue(issue.stripIndices.isNotEmpty())
    assertTrue(IssueCode.STRIP_TOO_THIN !in brick(inch(0, 1, 8)).codes())
  }

  @Test
  fun aTriangleIsAsThinAsItsNarrowestWidthNotItsTips() {
    // A right triangle 1/4" by 1": its tips come to points, but it is nowhere under 0.24" across;
    // one 1/16" by 1" is about 1/16" across.
    val wide = Polygon(listOf(Vec2(0.0, 0.0), Vec2(inch(1).nm, 0.0), Vec2(0.0, inch(0, 1, 4).nm)))
    assertTrue(IssueCode.STRIP_TOO_THIN !in face(wide).codes())
    val thin = Polygon(listOf(Vec2(0.0, 0.0), Vec2(inch(1).nm, 0.0), Vec2(0.0, inch(0, 1, 16).nm)))
    assertEquals(listOf(7), face(thin).single { it.code == IssueCode.STRIP_TOO_THIN }.stripIndices)
  }

  @Test
  fun aPartNoWiderThanTheEngineToleranceIsNotThere() {
    // A clip can keep a sliver a micron across; it is no strip at all, so it is not reported.
    fun rect(across: Double) =
      Polygon(
        listOf(Vec2(0.0, 0.0), Vec2(inch(1).nm, 0.0), Vec2(inch(1).nm, across), Vec2(0.0, across)),
      )
    assertTrue(IssueCode.STRIP_TOO_THIN !in face(rect(RecipeEngine.TOLERANCE_NM)).codes())
    assertTrue(IssueCode.STRIP_TOO_THIN in face(rect(2 * RecipeEngine.TOLERANCE_NM)).codes())
  }

  @Test
  fun aThinOuterStripStaysAThinStrip() {
    // A stripes board's side trim leaves its outer strip exactly as designed, so a thin one is a
    // thin strip even though the trim cuts it.
    val issues =
      audit(GrainMode.END_GRAIN, "black-walnut" to inch(0, 1, 16), "hard-maple" to inch(4))
    assertEquals(listOf(0), issues.single { it.code == IssueCode.STRIP_TOO_THIN }.stripIndices)
    assertTrue(IssueCode.EDGE_SLIVER !in issues.codes())
  }

  /** An end-grain face of one part of strip 7, cut to `shape`. */
  private fun face(shape: Polygon): List<Issue> {
    val strip = SourceStrip(7, "hard-maple", shape, StripRole.PLAIN, 0, 0)
    val board = Assembly("board", listOf(Part(strip, shape, Affine2.IDENTITY)), inch(1))
    val run = RecipeRun(Recipe(emptyList(), "board", View.END_GRAIN_FACE), mapOf("board" to board))
    return audit(GrainMode.END_GRAIN, Dimensions(inch(1), inch(1), inch(1)), run, woods, formatter)
  }

  @Test
  fun eighthInchStripIsFine() {
    val issues =
      audit(
        GrainMode.EDGE_GRAIN,
        "hard-maple" to inch(2),
        "black-walnut" to inch(0, 1, 8),
        "hard-maple" to inch(2),
      )
    assertTrue(IssueCode.STRIP_TOO_THIN !in issues.codes())
  }

  @Test
  fun endGrainThickness() {
    val f = "hard-maple" to inch(4)
    assertEquals(
      listOf(IssueCode.END_GRAIN_TOO_THIN),
      audit(GrainMode.END_GRAIN, f, thickness = inch(1)).codes(),
    )
    assertEquals(emptyList(), audit(GrainMode.END_GRAIN, f, thickness = inch(1, 1, 4)).codes())
    assertEquals(emptyList(), audit(GrainMode.EDGE_GRAIN, f, thickness = inch(1)).codes())
  }

  @Test
  fun avoidComesFirst() {
    val issues =
      audit(GrainMode.END_GRAIN, "teak" to inch(2), "red-oak" to inch(2), thickness = inch(1))
    assertEquals(Severity.AVOID, issues.first().severity)
    assertEquals(issues.map { it.severity }, issues.map { it.severity }.sortedDescending())
  }

  @Test
  fun unknownSpeciesIsIgnored() {
    assertEquals(emptyList(), audit(GrainMode.EDGE_GRAIN, "nonesuch" to inch(4)))
  }
}
