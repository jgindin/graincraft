package com.gindin.graincraft.core.audit

import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.rating
import com.gindin.graincraft.core.recipe.ArrangeRule
import com.gindin.graincraft.core.recipe.Part
import com.gindin.graincraft.core.recipe.RecipeEngine
import com.gindin.graincraft.core.recipe.RecipeRun
import com.gindin.graincraft.core.recipe.Step
import com.gindin.graincraft.core.recipe.StripRole
import com.gindin.graincraft.core.recipe.View
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Rating
import com.gindin.graincraft.core.wood.WoodSpecies
import com.gindin.graincraft.core.wood.Woods
import kotlin.math.roundToLong

/** How loudly an issue is shown; none of them blocks anything. */
enum class Severity {
  INFO,
  WARNING,
  AVOID,
}

enum class IssueCode {
  SPECIES_CAUTION,
  SPECIES_NOT_SUITABLE,
  JANKA_SPREAD,
  OILY_SPECIES,
  COLOR_BLEED,
  STRIP_TOO_THIN,
  END_GRAIN_TOO_THIN,
  JUICE_GROOVE_DOES_NOT_FIT,
  JUICE_GROOVE_TOO_DEEP,
  EDGE_PROFILE_TOO_BIG,
  TWO_GENERATION_CURE,
  MANY_PANELS,
  EDGE_SLIVER,
  FACE_GRAIN_WIDE_BOARD,
  FACE_GRAIN_KNIFE_MARKS,
  TOO_WIDE_FOR_DRUM_SANDER,
  WIDER_THAN_LUMBER,
}

data class Issue(
  val code: IssueCode,
  val severity: Severity,
  val title: String,
  val detail: String,
  val speciesIds: List<String> = emptyList(),
  val stripIndices: List<Int> = emptyList(),
)

private const val MAX_JANKA_SPREAD_LBF = 1100
internal val MIN_STRIP = Length.inches(0, 1, 8)
private val MIN_END_GRAIN_THICKNESS = Length.inches(1, 1, 4)

/**
 * Woodworking warnings for a board built by `run`, worst first and otherwise in a stable order.
 * Species ids the catalog does not know are skipped; the compiler reports those.
 */
fun audit(
  mode: GrainMode,
  finished: Dimensions,
  run: RecipeRun,
  woods: Woods,
  formatter: UnitFormatter,
): List<Issue> {
  val strips =
    run.recipe.steps.filterIsInstance<Step.Mill>().flatMap { m -> m.parts.flatMap { it.strips } }
  val species =
    strips.sortedBy { it.id }.map { it.speciesId }.distinct().mapNotNull { woods.byId(it) }
  val face = faceParts(run, finished)
  val atSides = trimmedSideParts(run, finished, face).toSet()
  val issues =
    speciesIssues(mode, species) +
      jankaSpread(species) +
      colorBleed(species) +
      thinStrips(face.filter { it !in atSides }, formatter) +
      endGrainThickness(mode, finished, formatter) +
      faceGrainIssues(mode, face, woods, formatter) +
      oily(species) +
      cure(run) +
      manyPanels(run) +
      edgeSlivers(run, finished, atSides.toList(), formatter)
  return issues.sortedByDescending { it.severity }
}

private fun speciesIssues(mode: GrainMode, species: List<WoodSpecies>): List<Issue> =
  species.mapNotNull { wood ->
    val rating = mode.rating(wood.suitability)
    val grain =
      when (mode) {
        GrainMode.EDGE_GRAIN -> "edge grain"
        GrainMode.END_GRAIN -> "end grain"
        GrainMode.FACE_GRAIN -> "a face-grain board"
      }
    when (rating.rating) {
      Rating.NOT_SUITABLE ->
        Issue(
          IssueCode.SPECIES_NOT_SUITABLE,
          Severity.AVOID,
          "${wood.name} is not suited to $grain.",
          rating.reasons.joinToString(" "),
          listOf(wood.id),
        )
      Rating.CAUTION ->
        Issue(
          IssueCode.SPECIES_CAUTION,
          Severity.WARNING,
          "${wood.name} needs care in $grain.",
          rating.reasons.joinToString(" "),
          listOf(wood.id),
        )
      Rating.RECOMMENDED -> null
    }
  }

private fun jankaSpread(species: List<WoodSpecies>): List<Issue> {
  val softest = species.minByOrNull { it.jankaLbf }
  val hardest = species.maxByOrNull { it.jankaLbf }
  if (
    softest == null ||
      hardest == null ||
      hardest.jankaLbf - softest.jankaLbf <= MAX_JANKA_SPREAD_LBF
  ) {
    return emptyList()
  }
  return listOf(
    Issue(
      IssueCode.JANKA_SPREAD,
      Severity.WARNING,
      "These woods differ a lot in hardness.",
      "${hardest.name} (${hardest.jankaLbf} lbf) is much harder than ${softest.name} " +
        "(${softest.jankaLbf} lbf). The softer wood sands away faster and can leave dips.",
      listOf(softest.id, hardest.id),
    ),
  )
}

private fun colorBleed(species: List<WoodSpecies>): List<Issue> {
  val bleeders = species.filter { bleeder ->
    bleeder.bleedsColor && species.any { it.raw.base.luminance > bleeder.raw.base.luminance }
  }
  if (bleeders.isEmpty()) return emptyList()
  val lighter = species.filter { other ->
    bleeders.any { other.raw.base.luminance > it.raw.base.luminance }
  }
  return listOf(
    Issue(
      IssueCode.COLOR_BLEED,
      Severity.INFO,
      "A colour-bleeding wood sits next to a lighter one.",
      "${bleeders.joinToString { it.name }} can stain " +
        "${lighter.joinToString { it.name }} when wet. Wipe glue squeeze-out right away and " +
        "avoid water-based finishes at first.",
      (bleeders + lighter).map { it.id }.distinct(),
    ),
  )
}

/**
 * The board's parts that show on its face: all of an end-grain face's, or the parts of an
 * edge-grain cross-section that reach the top.
 */
private fun faceParts(run: RecipeRun, finished: Dimensions): List<Part> {
  val parts = run.assemblies.getValue(run.recipe.board).parts
  if (run.recipe.view == View.END_GRAIN_FACE) return parts
  val top = finished.thickness.nanometres - RecipeEngine.TOLERANCE_NM
  return parts.filter { it.shape.bounds().y1 >= top }
}

/**
 * Parts narrower than 1/8" across the face, measured across each part's whole shape, so a
 * triangle's tips do not count. A part no wider than the engine's tolerance is not there at all,
 * and what the trim leaves of a shifted row at a side is an edge sliver, not a thin strip. A part
 * turned at an angle, such as a chevron's stripe, is cut on the bias by glue lines and the trim
 * into pieces far narrower than the strip, so it is measured across its strip's profile instead.
 * Mortar is reported as lines, everything else as strips.
 */
private fun thinStrips(parts: List<Part>, formatter: UnitFormatter): List<Issue> {
  val thin =
    parts
      .map { part ->
        val shape = if (part.fromStrip.axisAligned) part.shape else part.strip.profile
        part to Length(shape.minWidth().roundToLong())
      }
      .filter { (_, width) -> width < MIN_STRIP && width.nanometres > RecipeEngine.TOLERANCE_NM }
  val (mortar, strips) = thin.partition { (part, _) -> part.strip.role == StripRole.MORTAR }
  fun issue(thin: List<Pair<Part, Length>>, title: String, what: String, lines: String) =
    Issue(
      IssueCode.STRIP_TOO_THIN,
      Severity.WARNING,
      title,
      "$what is ${formatter.format(thin.minOf { it.second })}, under " +
        "${formatter.format(MIN_STRIP)}. Thin $lines are fragile and hard to glue.",
      thin.map { it.first.strip.speciesId }.distinct(),
      thin.map { it.first.strip.id }.distinct().sorted(),
    )
  return listOfNotNull(
    strips
      .takeIf { it.isNotEmpty() }
      ?.let { issue(it, "Some strips are very thin.", "The narrowest strip", "strips") },
    mortar
      .takeIf { it.isNotEmpty() }
      ?.let { issue(it, "The mortar lines are very thin.", "A mortar line", "lines") },
  )
}

private fun endGrainThickness(
  mode: GrainMode,
  finished: Dimensions,
  formatter: UnitFormatter,
): List<Issue> =
  if (mode == GrainMode.END_GRAIN && finished.thickness < MIN_END_GRAIN_THICKNESS) {
    listOf(
      Issue(
        IssueCode.END_GRAIN_TOO_THIN,
        Severity.WARNING,
        "This end-grain board is thin.",
        "At ${formatter.format(finished.thickness)} it is under " +
          "${formatter.format(MIN_END_GRAIN_THICKNESS)} and prone to cracking or warping.",
      ),
    )
  } else {
    emptyList()
  }

private fun oily(species: List<WoodSpecies>): List<Issue> {
  val oily = species.filter { it.oily }
  if (oily.isEmpty()) return emptyList()
  return listOf(
    Issue(
      IssueCode.OILY_SPECIES,
      Severity.INFO,
      "An oily wood is in this board.",
      "${oily.joinToString { it.name }} can resist glue. The plan wipes the glue faces with " +
        "acetone just before gluing.",
      oily.map { it.id },
    ),
  )
}

/** A board ripped from a glued panel and glued again is built in two generations. */
private fun cure(run: RecipeRun): List<Issue> {
  if (run.recipe.steps.none { it is Step.RipAssembly }) return emptyList()
  return listOf(
    Issue(
      IssueCode.TWO_GENERATION_CURE,
      Severity.INFO,
      "Let the first glue-up cure fully before ripping it.",
      "This board is glued twice: the first panel is ripped into pieces that are glued up again. " +
        "A joint that has not fully cured can open under the blade, so wait the full cure time " +
        "on the glue's label before ripping.",
    ),
  )
}

/** Past this many distinct panels, a painted grid is worth simplifying. */
private const val MANY_PANELS = 10

/** Each distinct painted row is a panel of its own to glue, flatten and crosscut. */
private fun manyPanels(run: RecipeRun): List<Issue> {
  val glues = run.recipe.steps.filterIsInstance<Step.Glue>()
  val panels = glues.count { it.rule == ArrangeRule.PANEL }
  if (glues.none { it.rule == ArrangeRule.PAINTED_ROWS } || panels <= MANY_PANELS) {
    return emptyList()
  }
  return listOf(
    Issue(
      IssueCode.MANY_PANELS,
      Severity.INFO,
      "This grid needs $panels different panels.",
      "Every row painted differently is a panel of its own to glue up, flatten and crosscut. " +
        "Rows painted alike, or as mirror images of each other, share a panel, so repeating " +
        "rows saves setups and glue-ups.",
    ),
  )
}
