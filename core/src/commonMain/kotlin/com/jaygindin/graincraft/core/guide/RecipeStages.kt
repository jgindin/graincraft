package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.layout.Piece
import com.jaygindin.graincraft.core.layout.layoutOf
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.MilledPart
import com.jaygindin.graincraft.core.recipe.Recipe
import com.jaygindin.graincraft.core.recipe.RecipeEngine
import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.SourceStrip
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.sum
import kotlin.math.abs
import kotlin.math.roundToLong

/** A milled strip with the counted part it is milled as. */
private class Milled(val strip: SourceStrip, val part: MilledPart)

/**
 * Reads a recipe's steps after milling as stages. Consecutive panel glue-ups and their splits are
 * one stage, consecutive long-grain flattens another (with any glue-up of the flattened panels edge
 * to edge), and consecutive crosscuts a third; every other step is a stage of its own.
 *
 * Panels are followed by name as the steps make them, so each stage describes the panels, slices
 * and glue-ups its own steps work on.
 */
internal class RecipeStages(private val recipe: Recipe) {
  private val milled: Map<String, Milled> =
    recipe.steps
      .filterIsInstance<Step.Mill>()
      .flatMap { m -> m.parts.flatMap { p -> p.strips.map { Milled(it, p) } } }
      .associateBy { "s${it.strip.id}" }

  /** Every species milled, in order of first appearance. */
  val species: List<String> = milled.values.map { it.strip.speciesId }.distinct()

  /** Each long-grain panel's strips as milled, one per part, left to right. */
  private val panelStrips = HashMap<String, List<Milled>>()
  private val panels = HashMap<String, GuidePanel>()
  private val flattenings =
    recipe.steps.filterIsInstance<Step.FlattenLongGrain>().associateBy { it.panel }
  private val slices = HashMap<String, Cut>()

  /** The length and width of each glue-up a trim may cut down. */
  private val sizes = HashMap<String, Pair<Length, Length>>()

  fun stages(g: GuideContext): List<Stage> {
    val runs = mutableListOf<MutableList<Step>>()
    var last: StageKind? = null
    for (step in recipe.steps) {
      val kind = kindOf(step) ?: continue
      if (kind == last && kind in GROUPED) runs.last() += step else runs += mutableListOf(step)
      last = kind
    }
    return runs.mapNotNull { stage(g, it) }
  }

  /** Null for the steps the build-and-mill stage covers. */
  private fun kindOf(step: Step): StageKind? =
    when (step) {
      is Step.Mill -> null
      is Step.Glue ->
        when {
          step.rule != ArrangeRule.PANEL -> StageKind.ARRANGE_AND_GLUE
          step.placements.all { it.assembly in milled } -> StageKind.GLUE_PANELS
          else -> StageKind.FLATTEN_PANELS
        }
      is Step.Split -> StageKind.GLUE_PANELS
      is Step.FlattenLongGrain -> StageKind.FLATTEN_PANELS
      is Step.Crosscut -> StageKind.CROSSCUT
      is Step.RipAssembly -> StageKind.RIP_ASSEMBLY
      is Step.FlattenEndGrain -> StageKind.FLATTEN_BOARD
      is Step.Trim -> StageKind.TRIM
    }

  private fun stage(g: GuideContext, steps: List<Step>): Stage? =
    when (val first = steps.first()) {
      is Step.Glue ->
        when (kindOf(first)) {
          StageKind.GLUE_PANELS -> gluePanels(g, steps)
          StageKind.ARRANGE_AND_GLUE -> arrangeAndGlue(g, arrangement(g, first))
          else -> flattenPanels(g, steps)
        }
      is Step.Split -> gluePanels(g, steps)
      is Step.FlattenLongGrain -> flattenPanels(g, steps)
      is Step.Crosscut -> crosscut(g, steps.filterIsInstance<Step.Crosscut>().map(::cut))
      is Step.FlattenEndGrain -> flattenBoard(g, first.method, first.allowance)
      is Step.Trim -> {
        val (length, width) = checkNotNull(sizes[first.assembly]) { "no ${first.assembly}" }
        trim(g, TrimCut(first.ends, length, width))
      }
      // A rip has no wording yet, as no pattern that rips an assembly is built so far.
      is Step.RipAssembly -> null
      is Step.Mill -> null
    }

  /** The panels glued, after any splits, in order. */
  private fun gluePanels(g: GuideContext, steps: List<Step>): Stage {
    val glued = mutableListOf<String>()
    for (step in steps) {
      when (step) {
        is Step.Glue -> {
          panelStrips[step.into] = step.placements.map { milled.getValue(it.assembly) }
          glued += step.into
        }
        is Step.Split -> {
          val strips = panelStrips.getValue(step.panel)
          step.names.zip(step.groups).forEach { (name, group) ->
            panelStrips[name] = group.map { strips[it] }
          }
          val at = glued.indexOf(step.panel)
          glued.removeAt(at)
          glued.addAll(at, step.names)
        }
        else -> Unit
      }
    }
    val made = glued.map(::panel)
    val first = made.first { !it.mortar }
    return gluePanels(g, made, flattenings[first.name]?.tool?.tool)
  }

  private fun panel(name: String): GuidePanel {
    val strips = panelStrips.getValue(name)
    val columns = mutableListOf<GuideStrip>()
    for (m in strips) {
      // The second board of a lamination widens the strip the first began.
      if (m.strip.laminationIndex > 0) {
        val prev = columns.removeAt(columns.lastIndex)
        columns += prev.copy(millWidth = prev.millWidth + m.part.width)
      } else {
        columns += GuideStrip(m.strip.speciesId, m.part.width)
      }
    }
    val part = strips.first().part
    val panel =
      GuidePanel(
        name,
        mortar = strips.all { it.strip.role == StripRole.MORTAR },
        strips = columns,
        millHeight = part.height,
        length = part.length,
      )
    panels[name] = panel
    sizes[name] = panel.length to panel.width
    return panel
  }

  /** A glue-up of flattened panels joins them edge to edge into one board. */
  private fun flattenPanels(g: GuideContext, steps: List<Step>): Stage {
    val flattened =
      steps.filterIsInstance<Step.FlattenLongGrain>().map {
        Flattened(panels.getValue(it.panel), it.to, it.tool.tool)
      }
    val joins = steps.filterIsInstance<Step.Glue>()
    for (join in joins) {
      val joined = join.placements.map { panels.getValue(it.assembly) }
      sizes[join.into] = joined.first().length to joined.map { it.width }.sum()
    }
    return flattenPanels(g, flattened, joined = joins.isNotEmpty())
  }

  private fun cut(step: Step.Crosscut): Cut {
    val cut = Cut(panels.getValue(step.from), step.count, step.thickness, step.kerf, step.depth)
    for (name in step.names) slices[name] = cut
    return cut
  }

  private fun arrangement(g: GuideContext, glue: Step.Glue): Arrangement {
    val cuts = glue.placements.map { slices.getValue(it.assembly) }
    val used = cuts.map { it.panel }.distinct()
    val panel1 = used.filter { !it.mortar }
    val rows = cuts.first { !it.panel.mortar }.count
    val width = panel1.map { it.width }.sum()
    val (length, pieces) = glueUp(g, glue, width)
    sizes[glue.into] = length to width
    return Arrangement(
      rule = glue.rule,
      panels = panel1,
      mortar = used.filter { it.mortar },
      rows = rows,
      shift = shift(glue, cuts, panel1.first()),
      length = length,
      width = width,
      pieces = pieces,
    )
  }

  /** How far the second row of `panel`'s slices lies across from the first. */
  private fun shift(glue: Step.Glue, cuts: List<Cut>, panel: GuidePanel): Length {
    val rows = glue.placements.filterIndexed { i, _ -> cuts[i].panel == panel }
    if (rows.size < 2) return Length.ZERO
    return Length(abs(rows[1].transform.ty - rows[0].transform.ty).roundToLong())
  }

  /**
   * The glue-up's length and its pieces from above, before the sides are trimmed, as the engine
   * assembles it. The steps up to this glue-up have no finished board yet, so the run is asked to
   * cover an empty one. The glue-up is moved so its first row's band starts at the origin, then
   * laid out at `width` across, so rows shifted past that band show ragged where they are cut off.
   */
  private fun glueUp(g: GuideContext, glue: Step.Glue, width: Length): Pair<Length, List<Piece>> {
    val prefix =
      recipe.copy(steps = recipe.steps.take(recipe.steps.indexOf(glue) + 1), board = glue.into)
    val result = RecipeEngine.run(prefix, Rect2(0.0, 0.0, 0.0, 0.0))
    val run = checkNotNull((result as? RecipeEngine.Result.Ok)?.run) { "the recipe fails: $result" }
    val board = run.assemblies.getValue(glue.into)
    val bounds = board.parts.map { it.shape.bounds() }
    val x0 = bounds.minOf { it.x0 }
    val y0 = bounds.minOf { it.y0 }
    val length = Length((bounds.maxOf { it.x1 } - x0).roundToLong())
    val toOrigin = Affine2.translate(-x0, -y0)
    val moved =
      board.copy(
        parts =
          board.parts.map {
            it.copy(shape = it.shape.transformed(toOrigin), fromStrip = toOrigin * it.fromStrip)
          },
      )
    val laidOut = RecipeRun(prefix, run.assemblies + (glue.into to moved))
    val size = Dimensions(length, width, g.design.finished.thickness)
    // Rows in order along the length, each from one side across, as they are glued.
    val pieces =
      layoutOf(laidOut, size)
        .pieces
        .sortedWith(
          compareBy({ p -> p.polygon.minOf { it.x } }, { p -> p.polygon.minOf { it.y } }),
        )
    return length to pieces
  }

  private companion object {
    val GROUPED = setOf(StageKind.GLUE_PANELS, StageKind.FLATTEN_PANELS, StageKind.CROSSCUT)
  }
}
