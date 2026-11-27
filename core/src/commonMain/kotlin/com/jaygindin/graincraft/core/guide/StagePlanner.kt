package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.fabrication.CutPart
import com.jaygindin.graincraft.core.fabrication.Fabrication
import com.jaygindin.graincraft.core.fabrication.FlatteningTool
import com.jaygindin.graincraft.core.fabrication.Lumber
import com.jaygindin.graincraft.core.fabrication.Panel
import com.jaygindin.graincraft.core.fabrication.PanelKind
import com.jaygindin.graincraft.core.fabrication.RowKind
import com.jaygindin.graincraft.core.layout.buildLayout
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Recipe
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods

/**
 * The step-by-step build guide for a recipe, in shop order: buying and milling, preparing, one
 * stage for each run of shop steps (consecutive panel glue-ups are one stage, as are consecutive
 * flattens and crosscuts), then edge details when the design has some, and the finish. Stages are
 * numbered from 1, and every measurement goes through `formatter`.
 *
 * `recipe` must run clean, as every pattern builder's recipe does: the arrangement is drawn from
 * the glue-up the engine assembles.
 */
fun planStages(
  design: BoardDesign,
  recipe: Recipe,
  parts: List<CutPart>,
  lumber: Lumber,
  woods: Woods,
  profile: ShopProfile,
  formatter: UnitFormatter,
): List<Stage> {
  val reader = RecipeStages(recipe)
  val g =
    GuideContext(
      design,
      recipe.view == View.EDGE_GRAIN_TOP,
      reader.species,
      woods,
      profile,
      formatter,
    )
  val stages =
    listOf(buyAndMill(g, parts, lumber), prepare(g)) +
      reader.stages(g) +
      listOfNotNull(edgeDetails(g), finish(g))
  return stages.mapIndexed { i, s -> s.copy(number = i + 1) }
}

/**
 * The step-by-step build guide for a compiled design, in shop order. Only the stages the board
 * needs are present, numbered from 1: edge grain skips slicing and the final flatten, and edge
 * details appear only when the design has some. Every measurement goes through `formatter`.
 */
fun planStages(
  design: BoardDesign,
  fabrication: Fabrication,
  parts: List<CutPart>,
  lumber: Lumber,
  woods: Woods,
  profile: ShopProfile,
  formatter: UnitFormatter,
): List<Stage> {
  val f = fabrication
  val edgeGrain = f.mode == GrainMode.EDGE_GRAIN
  val species = f.panels.flatMap { p -> p.strips.map { it.speciesId } }.distinct()
  val g = GuideContext(design, edgeGrain, species, woods, profile, formatter)
  val panels = f.panels.map { it.guide() }
  val flattened = f.panels.map { Flattened(it.guide(), it.flattenTo, it.flattening.tool) }
  val cuts =
    f.panels.mapNotNull { p ->
      f.slicesPerPanel[p.name]?.let { n ->
        Cut(p.guide(), n, checkNotNull(f.sliceThickness), profile.kerf, p.flattenTo)
      }
    }
  val split = panels.count { !it.mortar } > 1
  val stages =
    listOfNotNull(
      buyAndMill(g, parts, lumber),
      prepare(g),
      gluePanels(g, panels, f.panels.first().flattening.tool),
      flattenPanels(g, flattened, joined = edgeGrain && split),
      if (edgeGrain) null else crosscut(g, cuts),
      if (edgeGrain) null else arrangeAndGlue(g, arrangement(f, design, profile)),
      if (edgeGrain) null else flattenBoard(g, checkNotNull(f.finalFlatten), f.finalAllowance),
      trim(g, TrimCut(edgeGrain, f.glueUpLength, f.glueUpWidth)),
      edgeDetails(g),
      finish(g),
    )
  return stages.mapIndexed { i, s -> s.copy(number = i + 1) }
}

private fun Panel.guide(): GuidePanel =
  GuidePanel(
    name,
    kind == PanelKind.MORTAR,
    strips.map { GuideStrip(it.speciesId, it.millWidth) },
    millHeight,
    length,
  )

private fun arrangement(f: Fabrication, design: BoardDesign, profile: ShopProfile): Arrangement {
  val slices = f.rows.filter { it.kind != RowKind.MORTAR }
  val shift = slices.firstOrNull { it.shift > Length.ZERO }?.shift
  val rule =
    when {
      slices.any { it.rotated } -> ArrangeRule.ALTERNATE_ROTATED
      shift != null -> ArrangeRule.ALTERNATE_SHIFTED_WITH_MORTAR
      else -> ArrangeRule.SAME_WAY
    }
  val glueUp = Dimensions(f.glueUpLength, f.glueUpWidth, design.finished.thickness)
  val panels = f.panels.map { it.guide() }
  return Arrangement(
    rule = rule,
    panels = panels.filter { !it.mortar },
    mortar = panels.filter { it.mortar },
    rows = slices.size,
    shift = shift ?: Length.ZERO,
    length = f.glueUpLength,
    width = f.glueUpWidth,
    pieces = buildLayout(f, glueUp, profile).pieces,
  )
}

/** What every stage reads, with the wording helpers they share. */
internal class GuideContext(
  val design: BoardDesign,
  val edgeGrain: Boolean,
  /** Every species in the build, in order of first appearance. */
  val species: List<String>,
  val woods: Woods,
  val profile: ShopProfile,
  private val formatter: UnitFormatter,
) {
  fun f(length: Length): String = formatter.format(length)

  fun name(speciesId: String): String = woods.byId(speciesId)?.name ?: speciesId

  /** `"Teak and Wenge"` for the distinct species, in order. */
  fun names(speciesIds: Iterable<String>): String = joinAnd(speciesIds.distinct().map(::name))

  /** How a panel is named in a sentence: `"the board"`, `"panel 1"`, `"sub-panel 1A"`. */
  fun label(panel: GuidePanel): String =
    when {
      edgeGrain && panel.name == "1" -> "the board"
      panel.mortar && panel.name == "M" -> "the mortar panel"
      panel.name == "1" -> "panel 1"
      else -> "sub-panel ${panel.name}"
    }

  fun tool(tool: FlatteningTool): String =
    when (tool) {
      FlatteningTool.PLANER -> "thickness planer"
      FlatteningTool.DRUM_SANDER -> "drum sander"
      FlatteningTool.ROUTER_SLED -> "router sled"
      FlatteningTool.BELT_AND_ORBITAL -> "belt sander, then a random-orbit sander"
    }
}

internal fun joinAnd(items: List<String>): String =
  when (items.size) {
    0 -> ""
    1 -> items.single()
    else -> items.dropLast(1).joinToString(", ") + " and " + items.last()
  }

internal fun plural(count: Int, word: String): String =
  if (count == 1) "$count $word" else "$count ${word}s"

internal fun stage(
  kind: StageKind,
  title: String,
  steps: List<String>,
  callouts: List<Callout> = emptyList(),
  diagram: Diagram? = null,
): Stage = Stage(0, kind, title, steps, callouts, diagram)
