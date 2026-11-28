package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.validate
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

/** One strip of a painted row: `cells` neighbouring cells of one species. */
internal data class PaintedStrip(val speciesId: String, val woodRole: Int, val cells: Int)

/** A row of the board: the panel its slice comes from, and whether it is turned 180°. */
internal data class PaintedRow(val panel: Int, val rotated: Boolean)

/** The distinct panels of a painted grid and, for each row, the panel it is sliced from. */
internal data class PanelPlan(val panels: List<List<PaintedStrip>>, val rows: List<PaintedRow>)

/**
 * The panels of a painted grid, numbered 0, 1, … in the order the rows first use them. A row's key
 * is its strips (neighbouring cells of one species merged); a row that is another reversed shares
 * its panel, turned 180°. Both the builder and the editor's live panel count read this.
 */
internal fun PatternSpec.PixelGrid.panelPlan(): PanelPlan {
  val panels = mutableListOf<List<PaintedStrip>>()
  val known = HashMap<List<PaintedStrip>, Int>()
  val rows =
    (0 until rows).map { r ->
      val strips = stripsOf(r)
      known[strips]?.let { PaintedRow(it, rotated = false) }
        ?: known[strips.reversed()]?.let { PaintedRow(it, rotated = true) }
        ?: PaintedRow(panels.size, rotated = false).also {
          known[strips] = panels.size
          panels += strips
        }
    }
  return PanelPlan(panels, rows)
}

/**
 * Row `r`'s strips across the width. Cells merge by species, so a palette that lists a wood twice
 * gives both entries' cells the first entry's role.
 */
private fun PatternSpec.PixelGrid.stripsOf(r: Int): List<PaintedStrip> {
  val strips = mutableListOf<PaintedStrip>()
  for (c in 0 until columns) {
    val species = palette[cells[r * columns + c]]
    val last = strips.lastOrNull()
    if (last?.speciesId == species) {
      strips[strips.lastIndex] = last.copy(cells = last.cells + 1)
    } else {
      strips += PaintedStrip(species, palette.indexOf(species), 1)
    }
  }
  return strips
}

/**
 * A painted grid of square end-grain cells. The cell is the width over the columns, so the width is
 * exact and the length is a whole number of cells, which can differ from the target.
 *
 * Within a row, neighbouring cells of one species are one strip. Rows with the same strips share a
 * panel, and a row that is another reversed shares its panel turned 180°, so each distinct row is
 * glued, flattened and crosscut once into as many slices as rows use it. Panels are numbered 1, 2,
 * … in the order the rows first use them. A grid that turns out to be one panel is laid as the
 * phase 1 rules lay it, so a painted checker is the checkerboard's recipe.
 */
class PixelGridBuilder(private val pattern: PatternSpec.PixelGrid) : PatternBuilder {
  override fun build(
    mode: GrainMode,
    target: Dimensions,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): BuildOutcome {
    validate(mode, target, pattern)?.let {
      return BuildOutcome.Failed(it)
    }
    val cell = target.width / pattern.columns
    val actual = target.copy(length = cell * pattern.rows)
    val notes = listOfNotNull(squareLengthNote(actual.length, target.length, formatter))
    val (panels, rows) = pattern.panelPlan()
    val cells = splitEvenly(target.width, pattern.columns)
    val written = PaintedWriter(actual, cell, cells, panels, rows, profile).write()
    val roles = pattern.palette.indices.map { WoodRole("Wood ${it + 1}", RoleKind.MAIN) }
    return written.toOutcome(actual, notes.map(::FitNote), roles)
  }
}

/**
 * Writes every distinct panel, each split at the same cell boundaries when it is too wide (a strip
 * that crosses a boundary is milled as two), then every row from its panel's slices in painted
 * order. A slice keeps its panel's coordinates and every panel is as wide as the board, so a row is
 * placed with one transform whichever panel it comes from.
 */
private class PaintedWriter(
  private val actual: Dimensions,
  private val cell: Length,
  cellWidths: List<Length>,
  private val panels: List<List<PaintedStrip>>,
  private val rows: List<PaintedRow>,
  private val profile: ShopProfile,
) {
  private val writer = RecipeWriter()
  private val kerf = profile.kerf
  private val finalAllowance = profile.finalFlattenAllowance()
  private val sliceThickness = actual.thickness + finalAllowance
  private val milledCells = withSideTrim(cellWidths, profile.edgeTrimPerSide)
  private val width = milledCells.sum()
  private val flattening = longGrainFlattening(width, profile)
  private val slices = IntArray(panels.size).also { n -> rows.forEach { n[it.panel]++ } }

  /** Seeds run on across the panels, so no two strips of the board share their rings. */
  private var nextSeed = 0

  fun write(): Written {
    val limit = splitLimit(flattening, endGrainPanel = true, profile)
    val groups = splitPanel(milledCells, limit) ?: return noValidSplit(limit)
    val subPanels = panels.indices.map { millPanel(it, groups) }
    // Every panel is glued before any is flattened, and every one flattened before any is cut.
    for (name in subPanels.flatten()) {
      writer.add(Step.FlattenLongGrain(name, cell, flattening.allowance, flattening))
    }
    subPanels.forEachIndexed { k, names ->
      for (name in names) {
        val count = slices[k]
        val sliceNames = List(count) { "$name/$it" }
        writer.add(Step.Crosscut(name, count, sliceThickness, kerf, sliceNames, depth = cell))
      }
    }
    glueRows(subPanels)
    return recipeWithinLimits(writer.recipe(BOARD, View.END_GRAIN_FACE), profile)
  }

  /** Mills and glues panel `k + 1`, split by `groups` of cells; its sub-panels' names. */
  private fun millPanel(k: Int, groups: List<IntRange>): List<String> {
    val name = "${k + 1}"
    val names = subPanelNames(name, groups.size)
    val length = max((sliceThickness + kerf) * slices[k] + profile.endTrim, profile.minPanelLength)
    val columns = mutableListOf<List<Milled>>()
    val stripGroups = groups.mapIndexed { g, range ->
      val first = columns.size
      val target = MillTarget(names[g], cell + flattening.allowance, length)
      for ((strip, cells) in piecesWithin(panels[k], range)) {
        val spec = StripSpec(strip.speciesId, StripRole.PLAIN, strip.woodRole, nextSeed++)
        columns += listOf(writer.mill(spec, milledCells.slice(cells).sum(), target))
      }
      first until columns.size
    }
    writer.panel(name, columns, stripGroups, names)
    return names
  }

  /** The strips' parts that lie within `range` of cells, each with the cells it covers. */
  private fun piecesWithin(
    strips: List<PaintedStrip>,
    range: IntRange,
  ): List<Pair<PaintedStrip, IntRange>> {
    var start = 0
    return strips.mapNotNull { strip ->
      val cells = maxOf(start, range.first)..minOf(start + strip.cells - 1, range.last)
      start += strip.cells
      if (cells.isEmpty()) null else strip to cells
    }
  }

  private fun glueRows(subPanels: List<List<String>>) {
    val y0 = Length.ZERO - (width - actual.width) / 2
    val used = IntArray(panels.size)
    var x = Length.ZERO
    val placements = rows.flatMap { row ->
      val names = subPanels[row.panel].let { if (row.rotated) it.reversed() else it }
      val slice = used[row.panel]++
      val t = rowTransform(x, y0, cell, width, row.rotated)
      x += cell
      names.map { Placement("$it/$slice", t) }
    }
    writer.add(Step.Glue(BOARD, placements, rule()))
    writer.add(Step.FlattenEndGrain(BOARD, profile.endGrainFlattening, finalAllowance))
    val keep = Rect2(0.0, 0.0, actual.length.nm, actual.width.nm)
    writer.add(Step.Trim(BOARD, keep, ends = false))
  }

  /** One panel laid the same way, or turned in every other row, is a phase 1 arrangement. */
  private fun rule(): ArrangeRule =
    when {
      panels.size > 1 -> ArrangeRule.PAINTED_ROWS
      rows.none { it.rotated } -> ArrangeRule.SAME_WAY
      rows.withIndex().all { (i, row) -> row.rotated == (i % 2 == 1) } ->
        ArrangeRule.ALTERNATE_ROTATED
      else -> ArrangeRule.PAINTED_ROWS
    }
}
