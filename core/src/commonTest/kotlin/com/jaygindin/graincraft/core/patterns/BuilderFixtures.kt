package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.recipe.Part
import com.jaygindin.graincraft.core.recipe.Placement
import com.jaygindin.graincraft.core.recipe.Recipe
import com.jaygindin.graincraft.core.recipe.RecipeEngine
import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.SourceStrip
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.roundToLong
import kotlin.test.assertEquals
import kotlin.test.assertIs

internal fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

internal fun dims(l: Length, w: Length, t: Length = inch(1, 1, 2)) = Dimensions(l, w, t)

internal fun stripes(widths: List<Length>, rowHeight: Length = inch(1, 1, 2)) =
  PatternSpec.Stripes(widths.mapIndexed { i, w -> Strip("s$i", w) }, rowHeight)

internal fun outcome(
  mode: GrainMode,
  target: Dimensions,
  pattern: PatternSpec,
  profile: ShopProfile = ShopProfile(),
): BuildOutcome = builderFor(pattern).build(mode, target, profile, Examples.fmt)

internal fun build(
  mode: GrainMode,
  target: Dimensions,
  pattern: PatternSpec,
  profile: ShopProfile = ShopProfile(),
): BuildResult = assertIs<BuildOutcome.Ok>(outcome(mode, target, pattern, profile)).result

internal fun buildError(mode: GrainMode, target: Dimensions, pattern: PatternSpec): CompileError =
  assertIs<BuildOutcome.Failed>(outcome(mode, target, pattern)).error

internal inline fun <reified T : Step> Recipe.stepsOf(): List<T> = steps.filterIsInstance<T>()

internal fun Recipe.mill(): Step.Mill = assertIs<Step.Mill>(steps.first())

internal fun Recipe.glue(into: String): Step.Glue = stepsOf<Step.Glue>().single { it.into == into }

internal fun Recipe.flatten(panel: String): Step.FlattenLongGrain =
  stepsOf<Step.FlattenLongGrain>().single { it.panel == panel }

internal fun Recipe.crosscut(from: String): Step.Crosscut =
  stepsOf<Step.Crosscut>().single { it.from == from }

internal fun Recipe.millLength(strip: SourceStrip): Length =
  mill().parts.single { strip in it.strips }.length

/** The strips glued into a panel, left to right. */
internal fun Recipe.panelStrips(name: String): List<SourceStrip> {
  val byName = mill().parts.flatMap { it.strips }.associateBy { "s${it.id}" }
  return glue(name).placements.sortedBy { it.transform.tx }.map { byName.getValue(it.assembly) }
}

/** A panel's columns, left to right: one strip, or the boards of a lamination, each. */
internal fun Recipe.panelColumns(name: String): List<List<SourceStrip>> =
  panelStrips(name).groupBy { it.seedIndex }.values.toList()

private fun nm(x: Double) = Length(x.roundToLong())

internal val SourceStrip.width: Length
  get() = profile.bounds().let { nm(it.x1 - it.x0) }

internal val SourceStrip.height: Length
  get() = profile.bounds().let { nm(it.y1 - it.y0) }

internal fun finishedRect(result: BuildResult): Rect2 {
  val a = result.actual
  return when (result.recipe.view) {
    View.END_GRAIN_FACE ->
      Rect2(0.0, 0.0, a.length.nanometres.toDouble(), a.width.nanometres.toDouble())
    View.EDGE_GRAIN_TOP,
    View.FACE_GRAIN_TOP ->
      Rect2(0.0, 0.0, a.width.nanometres.toDouble(), a.thickness.nanometres.toDouble())
  }
}

internal fun run(result: BuildResult): RecipeRun {
  val outcome = RecipeEngine.run(result.recipe, finishedRect(result))
  return assertIs<RecipeEngine.Result.Ok>(outcome, "expected a clean run but was $outcome").run
}

/** The finished board's parts, across its width from y = 0 for end grain, x = 0 for edge grain. */
internal fun RecipeRun.boardParts(): List<Part> = assemblies.getValue(recipe.board).parts

/**
 * The visible strips across the finished width, as (species, width): an edge-grain board's parts
 * (laminations merged), or the first end-grain row's.
 */
internal fun RecipeRun.faceColumns(): List<Pair<String, Length>> {
  val parts = boardParts()
  return if (recipe.view != View.END_GRAIN_FACE) {
    parts
      .groupBy { it.strip.seedIndex }
      .values
      .map { group -> group.map { it.shape.bounds() } to group.first().strip.speciesId }
      .sortedBy { (bounds, _) -> bounds.minOf { it.x0 } }
      .map { (bounds, species) -> species to nm(bounds.maxOf { it.x1 } - bounds.minOf { it.x0 }) }
  } else {
    parts
      .filter { it.shape.bounds().x0 < 1.0 }
      .sortedBy { it.shape.bounds().y0 }
      .map { it.strip.speciesId to it.shape.bounds().let { b -> nm(b.y1 - b.y0) } }
  }
}

/** One row of an end-grain board, read from the board glue-up's placements. */
internal data class RowView(
  val start: Length,
  val height: Length,
  val placements: List<Placement>,
) {
  val assemblies: List<String>
    get() = placements.map { it.assembly }
}

/** Rows in order along the length; a row's height runs to the next row's start. */
internal fun RecipeRun.rows(actualLength: Length): List<RowView> {
  val starts =
    recipe.glue(recipe.board).placements.groupBy { p ->
      val slice = assemblies.getValue(p.assembly).parts.map { it.shape.transformed(p.transform) }
      nm(slice.minOf { it.bounds().x0 })
    }
  val keys = starts.keys.sorted()
  return keys.mapIndexed { i, start ->
    val end = keys.getOrElse(i + 1) { actualLength }
    RowView(start, end - start, starts.getValue(start))
  }
}

/** A placement's transform relative to `base`'s, so a row's turn or shift shows on its own. */
internal fun relative(p: Placement, base: Placement): Affine2 =
  p.transform * base.transform.inverse()

internal fun assertRotated180(t: Affine2, message: String) {
  assertEquals(listOf(-1.0, 0.0, 0.0, -1.0), listOf(t.a, t.b, t.c, t.d), message)
}

internal fun assertTranslation(t: Affine2, message: String): Pair<Length, Length> {
  assertEquals(listOf(1.0, 0.0, 0.0, 1.0), listOf(t.a, t.b, t.c, t.d), message)
  return nm(t.tx) to nm(t.ty)
}
