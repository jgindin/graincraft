package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.fabrication.validate
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Placement
import com.jaygindin.graincraft.core.recipe.RipLine
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.shop.longGrainFlattening
import com.jaygindin.graincraft.core.shop.splitLimit
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.units.max

internal const val PANEL_2 = "2"

/** With three strips to a cell, the middle one is the contrasting wood. */
private const val THREE_STRIPS = 3

/**
 * Square cells of strips, every other one turned so its strips run the other way, like a woven
 * basket. It takes two generations of glue-up:
 * 1. panel 1 is one group of the cell's strips per cell, flattened to the cell size and ripped
 *    between the groups into sticks a cell square;
 * 2. panel 2 is the sticks side by side, every other one turned 90° about its length. It is not
 *    flattened, because that would leave the turned cells short of square; it is crosscut into
 *    rows, and every other row is shifted one cell across, which swaps the weave.
 *
 * The length is a whole number of cells, as close to the target cell as a whole count gets. The
 * width is filled by trimming.
 */
class BasketweaveBuilder(private val pattern: PatternSpec.Basketweave) : PatternBuilder {
  override fun build(
    mode: GrainMode,
    target: Dimensions,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): BuildOutcome {
    validate(mode, target, pattern)?.let {
      return BuildOutcome.Failed(it)
    }
    val rows = roundedCount(target.length, pattern.targetCell)
    val cell = target.length / rows
    // Rounding the cell to the nanometre moves the length by at most a nanometre a row.
    val actual = target.copy(length = cell * rows)
    val woods = pattern.cellStrips.distinct()
    val strips = pattern.cellStrips.map { StripSpec(it, StripRole.PLAIN, woods.indexOf(it), 0) }
    val written = BasketweaveWriter(actual, cell, rows, strips, profile).write()
    return written.toOutcome(actual, emptyList(), roles())
  }

  /** One role per species in strip order; the middle of three strips is the contrast. */
  private fun roles(): List<WoodRole> {
    val strips = pattern.cellStrips
    val middle = strips.getOrNull(1)?.takeIf { strips.size == THREE_STRIPS }
    return strips.distinct().mapIndexed { i, s ->
      WoodRole("Wood ${i + 1}", if (s == middle) RoleKind.CONTRAST else RoleKind.MAIN)
    }
  }
}

/**
 * Writes the two generations. Panel 1's cells are `c + k` apart, so ripping down the middle of the
 * kerf between them leaves each stick exactly `c` wide: a cell's first and last strips are milled
 * `k/2` wider wherever a rip runs beside them, and a sub-panel's outer strips are not.
 */
private class BasketweaveWriter(
  private val actual: Dimensions,
  private val cell: Length,
  private val rows: Int,
  private val strips: List<StripSpec>,
  private val profile: ShopProfile,
) {
  private val writer = RecipeWriter()
  private val kerf = profile.kerf
  private val finalMethod = profile.endGrainFlattening
  private val finalAllowance =
    profile.endGrainFlattenAllowance[finalMethod] ?: profile.panelFlattenAllowance
  private val sliceThickness = actual.thickness + finalAllowance

  private val pitch = (cell + kerf).nm

  /** Enough sticks that a row shifted by one cell still covers the width and its side trim. */
  private val sticks = ceilDiv(actual.width + profile.edgeTrimPerSide * 2 + cell, cell)
  private val flattening = longGrainFlattening(cell * sticks + kerf * (sticks - 1), profile)
  private val stripWidths = splitEvenly(cell, strips.size)

  fun write(): Written {
    // Panel 1 is ripped, never crosscut, so only the flattening tool limits its width. A sub-panel
    // of g cells is g·c + (g − 1)·k wide, which fits the limit when g·(c + k) fits limit + k.
    val limit = splitLimit(flattening, endGrainPanel = false, profile)
    val cells = splitPanel(List(sticks) { cell + kerf }, limit?.let { it + kerf })
    // Panel 2 is crosscut but never flattened, so only the crosscut limits its width.
    val crosscut = profile.crosscutMaxWidth
    val sticksOf2 = splitPanel(List(sticks) { cell }, crosscut)
    if (cells == null || sticksOf2 == null) {
      return if (cells == null) noValidSplit(limit)
      else Written.Failed(CompileError.NoValidSplit(PANEL_2, crosscut))
    }
    val names = subPanelNames(PANEL_1, cells.size)
    millPanel1(cells, names)
    for (name in names) {
      writer.add(Step.FlattenLongGrain(name, cell, flattening.allowance, flattening))
    }
    val stickNames = cells.flatMapIndexed { panel, range -> rip(names[panel], panel, range) }
    val panel2 = gluePanel2(cells, stickNames, sticksOf2)
    for (name in panel2) {
      val slices = List(rows) { "$name/$it" }
      writer.add(Step.Crosscut(name, rows, sliceThickness, kerf, slices, depth = cell))
    }
    glueRows(panel2)
    return recipeWithinLimits(writer.recipe(BOARD, View.END_GRAIN_FACE), profile)
  }

  private fun millPanel1(cells: List<IntRange>, names: List<String>) {
    val n = strips.size
    val length = max((sliceThickness + kerf) * rows + profile.endTrim, profile.minPanelLength)
    val halfKerf = kerf / 2
    val columns = mutableListOf<List<Milled>>()
    cells.forEachIndexed { panel, range ->
      val target = MillTarget(names[panel], cell + flattening.allowance, length)
      for (c in range) {
        strips.forEachIndexed { j, spec ->
          var width = stripWidths[j]
          if (j == 0 && c != range.first) width += halfKerf
          if (j == n - 1 && c != range.last) width += halfKerf
          columns += listOf(writer.mill(spec.copy(seedIndex = c * n + j), width, target))
        }
      }
    }
    val stripGroups = cells.map { r -> r.first * n until (r.last + 1) * n }
    writer.panel(PANEL_1, columns, stripGroups, names)
  }

  /**
   * Where cell [s] of sub-panel [panel] starts across panel 1. Sub-panels keep panel 1's
   * coordinates, and every earlier cell takes `c + k` but the last of each earlier sub-panel, `c`.
   */
  private fun cellX(s: Int, panel: Int): Double = s * pitch - panel * kerf.nm

  /**
   * Sub-panel [name]'s sticks, one per cell of [cells], named in order; a one-cell sub-panel is a
   * stick already.
   */
  private fun rip(name: String, panel: Int, cells: IntRange): List<String> {
    if (cells.count() == 1) return listOf(name)
    // Pointing down the panel, the lines' normal points along x, so the pieces go left to right.
    val lines =
      (cells.first + 1..cells.last).map { RipLine(Vec2(cellX(it, panel) - kerf.nm / 2, 0.0), DOWN) }
    val names = List(cells.count()) { "$name/$it" }
    writer.add(Step.RipAssembly(name, lines, kerf, names, depth = cell))
    return names
  }

  /**
   * Each stick keeps its sub-panel's coordinates, so it is moved from where it was ripped to its
   * place in panel 2. A turned stick is turned a quarter about its length, which is a quarter turn
   * in the plane across the fibres. Panel 2 is split between the sticks of [groups] into sub-panels
   * narrow enough to crosscut, whose names it returns; they keep panel 2's coordinates.
   */
  private fun gluePanel2(
    cells: List<IntRange>,
    stickNames: List<String>,
    groups: List<IntRange>,
  ): List<String> {
    val placements = cells.flatMapIndexed { panel, range ->
      range.map { s ->
        val from = cellX(s, panel)
        val at = s * cell.nm
        val t =
          if (s % 2 == 1) {
            Affine2.translate(at + cell.nm, -from) * Affine2.rotateQuarterTurns(1)
          } else {
            Affine2.translate(at - from, 0.0)
          }
        Placement(stickNames[s], t)
      }
    }
    writer.add(Step.Glue(PANEL_2, placements, ArrangeRule.STICKS_ALTERNATE_TURNED))
    val names = subPanelNames(PANEL_2, groups.size)
    if (groups.size > 1) {
      // Every stick holds one part per strip of the cell, in placement order.
      val n = strips.size
      val parts = groups.map { r -> (r.first * n until (r.last + 1) * n).toList() }
      writer.add(Step.Split(PANEL_2, parts, names))
    }
    return names
  }

  /**
   * A slice's cross-section, x across panel 2 and y through the stick, goes to the board as (y
   * along it, x across it), and a row takes one slice of each sub-panel of [panel2] with the same
   * transform. Shifted and unshifted rows overlap across `(m − 1)·c`, and that overlap is centred
   * on the board; a shifted row moves all its slices together.
   */
  private fun glueRows(panel2: List<String>) {
    val across = (actual.width - cell * (sticks + 1)) / 2
    val placements =
      (0 until rows).flatMap { i ->
        val y = if (i % 2 == 1) across + cell else across
        val t = Affine2(0.0, 1.0, 1.0, 0.0, (cell * i).nm, y.nm)
        panel2.map { Placement("$it/$i", t) }
      }
    writer.add(Step.Glue(BOARD, placements, ArrangeRule.ROWS_SHIFTED_BY_CELL))
    writer.add(Step.FlattenEndGrain(BOARD, finalMethod, finalAllowance))
    val keep = Rect2(0.0, 0.0, actual.length.nm, actual.width.nm)
    writer.add(Step.Trim(BOARD, keep, ends = false))
  }

  private companion object {
    val DOWN = Vec2(0.0, -1.0)
  }
}

private fun ceilDiv(a: Length, b: Length): Int =
  ((a.nanometres + b.nanometres - 1) / b.nanometres).toInt()
