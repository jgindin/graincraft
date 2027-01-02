package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.recipe.RecipeRun
import com.gindin.graincraft.core.recipe.Step
import com.gindin.graincraft.core.recipe.View
import com.gindin.graincraft.core.shop.FlatteningTool
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import kotlin.jvm.JvmName

/**
 * The step-by-step build guide for a recipe run, in shop order: buying and milling, preparing, one
 * stage for each run of shop steps (consecutive panel glue-ups are one stage, as are consecutive
 * flattens and crosscuts), then edge details when the design has some, and the finish. Stages are
 * numbered from 1, and every measurement goes through `formatter`.
 *
 * The arrangement is drawn from the glue-ups `run` assembled.
 */
fun planStages(
  design: BoardDesign,
  run: RecipeRun,
  parts: List<CutPart>,
  woods: Woods,
  profile: ShopProfile,
  formatter: UnitFormatter,
): List<Stage> {
  val reader = RecipeStages(run)
  val g = guideContext(design, run, reader.species, woods, profile, formatter)
  val rows = parts.map { MillRow(it, it.count, from = null) }
  val stages =
    listOf(mill(g, rows), prepare(g)) + reader.stages(g) + listOfNotNull(edgeDetails(g), finish(g))
  return stages.mapIndexed { i, s -> s.copy(number = i + 1) }
}

/** What the stages of [run] read; [species] is every species in it. */
internal fun guideContext(
  design: BoardDesign,
  run: RecipeRun,
  species: List<String>,
  woods: Woods,
  profile: ShopProfile,
  formatter: UnitFormatter,
): GuideContext =
  GuideContext(
    design,
    run.recipe.view != View.END_GRAIN_FACE,
    run.recipe.steps.any { it is Step.RipAssembly },
    species,
    woods,
    profile,
    formatter,
  )

/** What every stage reads, with the wording helpers they share. */
internal class GuideContext(
  val design: BoardDesign,
  val edgeGrain: Boolean,
  /**
   * Whether a panel is glued from pieces cut from another, so every stage names the panel it works
   * on and says which one it uses up.
   */
  val generations: Boolean,
  /** Every species in the build, in order of first appearance. */
  val species: List<String>,
  val woods: Woods,
  val profile: ShopProfile,
  private val formatter: UnitFormatter,
) {
  fun f(length: Length): String = formatter.format(length)

  /** A length that comes from an angle, to the 64th with its decimal: `55/64" (0.866")`. */
  fun fp(length: Length): String = formatter.formatPrecise(length)

  /** A setting finer than the user's precision, such as a resaw fence: `27/32"`. */
  fun fine(length: Length): String = formatter.formatFine(length)

  fun name(speciesId: String): String = woods.byId(speciesId)?.name ?: speciesId

  /** `"Teak and Wenge"` for the distinct species, in order. */
  fun names(speciesIds: Iterable<String>): String = joinAnd(speciesIds.distinct().map(::name))

  /**
   * How a panel is named in a sentence: `"the board"`, `"panel 1"`, `"panel 2"`, `"sub-panel 1A"`.
   */
  fun label(panel: GuidePanel): String =
    when {
      edgeGrain && panel.name == "1" -> "the board"
      panel.mortar && panel.name == "M" -> "the mortar panel"
      panel.name.all { it.isDigit() } -> "panel ${panel.name}"
      else -> "sub-panel ${panel.name}"
    }

  /**
   * Panels named together: `"sub-panels 2A and 2B"`, `"panel 2"`. Sub-panels share one noun so the
   * list reads as a phrase rather than a repeat.
   */
  fun labels(panels: List<GuidePanel>): String {
    val named = panels.map(::label)
    return if (named.size > 1 && named.all { it.startsWith("sub-panel ") }) {
      "sub-panels " + joinAnd(panels.map { it.name })
    } else joinAnd(named)
  }

  fun tool(tool: FlatteningTool): String =
    when (tool) {
      FlatteningTool.PLANER -> "thickness planer"
      FlatteningTool.DRUM_SANDER -> "drum sander"
      FlatteningTool.ROUTER_SLED -> "router sled"
      FlatteningTool.BELT_AND_ORBITAL -> "belt sander, then a random-orbit sander"
    }
}

fun joinAnd(items: List<String>, last: String = " and "): String =
  when (items.size) {
    0 -> ""
    1 -> items.single()
    else -> items.dropLast(1).joinToString(", ") + last + items.last()
  }

/** A run of numbered things, `strips 1–4`, or `strip 3` when the run is one. */
internal fun numbered(word: String, range: IntRange): String =
  if (range.first == range.last) "$word ${range.first}" else "${word}s ${range.first}–${range.last}"

internal fun plural(count: Int, word: String): String =
  if (count == 1) "$count $word" else "$count ${word}s"

internal fun stage(
  kind: StageKind,
  title: String,
  steps: List<String>,
  callouts: List<Callout> = emptyList(),
  diagram: Diagram? = null,
): Stage = stage(kind, title, steps.map { StageStep.Text(it) }, callouts, diagram)

@JvmName("stageOfSteps")
internal fun stage(
  kind: StageKind,
  title: String,
  steps: List<StageStep>,
  callouts: List<Callout> = emptyList(),
  diagram: Diagram? = null,
): Stage = Stage(0, kind, title, steps, callouts, diagram)
