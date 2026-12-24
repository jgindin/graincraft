package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.fabrication.STRIP_RANGE
import com.jaygindin.graincraft.core.fabrication.stripOutOfRange
import com.jaygindin.graincraft.core.fabrication.validate
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Placement
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.shop.longGrainFlattening
import com.jaygindin.graincraft.core.shop.splitLimit
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.units.max
import com.jaygindin.graincraft.core.units.sum

/** A species whose strips are all narrower than this is an accent. */
private val ACCENT_BELOW = Length.inches(0, 1, 2)

/**
 * Split edge-grain boards are left this proud of `T`, so the joint between them can be levelled.
 */
private val SPLIT_BOARD_PROUD = Length.inches(0, 1, 32)

/**
 * Stripes scale to the width. Edge grain is one board of full-length strips on edge, face grain the
 * same with the strips lying flat; end grain crosscuts the panel into rows of the pattern's row
 * height, all the same way round.
 */
class StripesBuilder(private val pattern: PatternSpec.Stripes) : PatternBuilder {
  override fun build(
    mode: GrainMode,
    target: Dimensions,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): BuildOutcome {
    // Validation bounds every strip first, so the scaling arithmetic cannot overflow.
    val widths by lazy { stripeWidths(pattern.strips.map { it.width }, target.width) }
    (validate(mode, target, pattern) ?: tooNarrow(widths))?.let {
      return BuildOutcome.Failed(it)
    }
    val species = pattern.strips.map { it.speciesId }
    val woods = species.distinct()
    val milled = withSideTrim(widths, profile.edgeTrimPerSide)
    val columns = species.mapIndexed { i, s ->
      Column(s, milled[i], StripRole.PLAIN, woods.indexOf(s))
    }
    val written =
      when (mode) {
        GrainMode.EDGE_GRAIN -> writeEdgeGrain(target, columns, profile)
        GrainMode.FACE_GRAIN -> writeFaceGrain(target, columns, profile)
        GrainMode.END_GRAIN -> {
          val rows = stripeRowHeights(target.length, pattern.rowHeight).map { SliceRow(it) }
          writeEndGrain(EndGrainBoard(target, columns, rows, null, ArrangeRule.SAME_WAY), profile)
        }
      }
    return written.toOutcome(target, emptyList(), stripeRoles(species, widths))
  }
}

/** One role per species in strip order; a species only in narrow strips is an accent. */
internal fun stripeRoles(species: List<String>, widths: List<Length>): List<WoodRole> =
  species.distinct().mapIndexed { i, s ->
    val accent = species.indices.filter { species[it] == s }.all { widths[it] < ACCENT_BELOW }
    WoodRole("Wood ${i + 1}", if (accent) RoleKind.ACCENT else RoleKind.MAIN)
  }

/**
 * Scales widths proportionally so they sum to `total`, rounds each to 1/64" and gives the rounding
 * remainder to the widest strip (the first of equals).
 */
internal fun stripeWidths(widths: List<Length>, total: Length): List<Length> {
  val sum = widths.sum().nanometres
  val scaled = widths.map { w ->
    Length((2 * w.nanometres * total.nanometres + sum).floorDiv(2 * sum)).roundToSixtyFourth()
  }
  val remainder = total - scaled.sum()
  if (remainder == Length.ZERO) return scaled
  val widest = scaled.indices.maxByOrNull { scaled[it].nanometres }!!
  // maxByOrNull keeps the first of equal maxima, so ties go to the earlier strip.
  return scaled.mapIndexed { i, w -> if (i == widest) w + remainder else w }
}

/** A narrow strip beside much wider ones can scale down to almost nothing. */
internal fun tooNarrow(widths: List<Length>): CompileError? {
  val index = widths.indexOfFirst { it < STRIP_RANGE.start }
  return if (index >= 0) stripOutOfRange(index) else null
}

/** End-grain rows that sum to the length exactly, as close to `rowHeight` as a whole count gets. */
internal fun stripeRowHeights(length: Length, rowHeight: Length): List<Length> =
  splitEvenly(length, roundedCount(length, rowHeight))

/**
 * Strips are milled `T` plus the edge-grain allowance thick and glued on edge into one board, split
 * into sub-panels when wider than the flattening tool. A strip wider than the thickest stock is
 * laminated from two boards, the first taking the odd nanometre.
 */
private fun writeEdgeGrain(
  target: Dimensions,
  columns: List<Column>,
  profile: ShopProfile,
): Written {
  val thickest = profile.surfacedThickness.values.maxOrNull() ?: target.width
  return writeLongGrain(target, columns, profile, View.EDGE_GRAIN_TOP) { writer, i, into ->
    val c = columns[i]
    val spec = StripSpec(c.speciesId, c.role, c.woodRole, seedIndex = i)
    if (c.width > thickest) {
      val first = c.width / 2
      listOf(
        writer.mill(spec, first, into, laminated = true),
        writer.mill(spec.copy(laminationIndex = 1), c.width - first, into, laminated = true),
      )
    } else {
      listOf(writer.mill(spec, c.width, into))
    }
  }
}

/**
 * Face-grain strips lie flat, milled `T` plus the allowance thick from the stock and never
 * laminated, so a board thicker than the thickest stock allows can't be built. Every strip, however
 * narrow, has a heart side, alternating down, up, down… from the first, so the cupping of the
 * boards tends to cancel.
 */
private fun writeFaceGrain(
  target: Dimensions,
  columns: List<Column>,
  profile: ShopProfile,
): Written {
  val height = target.thickness + profile.edgeGrainFlattenAllowance
  val thickest = profile.surfacedThickness.values.maxOrNull()
  if (thickest != null && height > thickest) {
    return Written.Failed(CompileError.FaceGrainTooThick(height, thickest))
  }
  return writeLongGrain(target, columns, profile, View.FACE_GRAIN_TOP) { writer, i, into ->
    val c = columns[i]
    val spec = StripSpec(c.speciesId, c.role, c.woodRole, seedIndex = i, heartUp = i % 2 == 1)
    listOf(writer.mill(spec, c.width, into))
  }
}

/**
 * One board of full-length strips milled `T` plus the edge-grain allowance thick, `mill` writing
 * each column's boards, split into sub-panels when wider than the flattening tool. Split boards are
 * flattened proud, joined, and levelled by trimming to `T`.
 */
private fun writeLongGrain(
  target: Dimensions,
  columns: List<Column>,
  profile: ShopProfile,
  view: View,
  mill: (RecipeWriter, Int, MillTarget) -> List<Milled>,
): Written {
  val widths = columns.map { it.width }
  val flattening = longGrainFlattening(widths.sum(), profile)
  val limit = splitLimit(flattening, endGrainPanel = false, profile)
  val groups = splitPanel(widths, limit) ?: return noValidSplit(limit)
  val names = subPanelNames(PANEL_1, groups.size)
  val panelOf = panelOfEach(groups, names)
  val t = target.thickness
  val height = t + profile.edgeGrainFlattenAllowance
  val length = max(target.length + profile.endTrim, profile.minPanelLength)
  val writer = RecipeWriter()
  val milled = columns.indices.map { i -> mill(writer, i, MillTarget(panelOf[i], height, length)) }
  writer.panel(PANEL_1, milled, groups, names)
  val flattenTo = if (names.size == 1) t else t + SPLIT_BOARD_PROUD
  for (name in names) {
    writer.add(Step.FlattenLongGrain(name, flattenTo, height - flattenTo, flattening))
  }
  val board = if (names.size == 1) PANEL_1 else BOARD
  if (names.size > 1) {
    val joined = names.map { Placement(it, Affine2.IDENTITY) }
    writer.add(Step.Glue(BOARD, joined, ArrangeRule.PANEL))
  }
  val e = profile.edgeTrimPerSide
  writer.add(Step.Trim(board, Rect2(e.nm, 0.0, (e + target.width).nm, t.nm), ends = true))
  return recipeWithinLimits(writer.recipe(board, view), profile)
}
