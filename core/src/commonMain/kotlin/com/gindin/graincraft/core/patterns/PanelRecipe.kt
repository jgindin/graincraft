package com.gindin.graincraft.core.patterns

import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.fabrication.CompileError
import com.gindin.graincraft.core.geometry.Affine2
import com.gindin.graincraft.core.geometry.Polygon
import com.gindin.graincraft.core.geometry.Rect2
import com.gindin.graincraft.core.recipe.ArrangeRule
import com.gindin.graincraft.core.recipe.BevelRip
import com.gindin.graincraft.core.recipe.MilledPart
import com.gindin.graincraft.core.recipe.Placement
import com.gindin.graincraft.core.recipe.Recipe
import com.gindin.graincraft.core.recipe.SourceStrip
import com.gindin.graincraft.core.recipe.Step
import com.gindin.graincraft.core.recipe.StripRole
import com.gindin.graincraft.core.recipe.View
import com.gindin.graincraft.core.shop.LongGrainFlattening
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.shop.longGrainFlattening
import com.gindin.graincraft.core.shop.splitLimit
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.max
import com.gindin.graincraft.core.units.sum

internal const val PANEL_1 = "1"
internal const val MORTAR_PANEL = "M"
internal const val BOARD = "board"

internal val Length.nm: Double
  get() = nanometres.toDouble()

/** One strip across panel 1; `width` is as milled, side-trim allowance included. */
internal data class Column(
  val speciesId: String,
  val width: Length,
  val role: StripRole,
  val woodRole: Int,
)

/** One row of an end-grain glue-up, along the board's length. */
internal data class SliceRow(
  val height: Length,
  val mortar: Boolean = false,
  val rotated: Boolean = false,
  val shift: Length = Length.ZERO,
)

/** The boards mortar rows are sliced from; `width` is the mortar width on the board's face. */
internal data class Mortar(val speciesId: String, val width: Length, val woodRole: Int)

/** An end-grain board: panel 1's strips, the rows of slices, and brick's mortar, if any. */
internal class EndGrainBoard(
  val actual: Dimensions,
  val columns: List<Column>,
  val rows: List<SliceRow>,
  val mortar: Mortar?,
  val rule: ArrangeRule,
)

/** A recipe, or why the shop can't build one. */
internal sealed interface Written {
  data class Ok(val recipe: Recipe) : Written

  data class Failed(val error: CompileError) : Written
}

internal fun Written.toOutcome(
  actual: Dimensions,
  notes: List<FitNote>,
  roles: List<WoodRole>,
): BuildOutcome =
  when (this) {
    is Written.Ok -> BuildOutcome.Ok(BuildResult(recipe, actual, notes, roles))
    is Written.Failed -> BuildOutcome.Failed(error)
  }

/** The recipe, or the first cut the shop's saw can't make. */
internal fun recipeWithinLimits(recipe: Recipe, profile: ShopProfile): Written =
  shopLimitError(recipe, profile)?.let { Written.Failed(it) } ?: Written.Ok(recipe)

/** `splitPanel` only fails under a limit, so `limit` is set here. */
internal fun noValidSplit(limit: Length?): Written =
  Written.Failed(CompileError.NoValidSplit(PANEL_1, checkNotNull(limit)))

/** The two outer strips are milled `e` wider for trimming the sides; a lone strip gets both. */
internal fun withSideTrim(widths: List<Length>, e: Length): List<Length> =
  widths.mapIndexed { i, w ->
    w + (if (i == 0) e else Length.ZERO) + (if (i == widths.lastIndex) e else Length.ZERO)
  }

/** What one strip is, apart from its size; `heartUp` as [SourceStrip.heartUp]. */
internal data class StripSpec(
  val speciesId: String,
  val role: StripRole,
  val woodRole: Int,
  val seedIndex: Int,
  val laminationIndex: Int = 0,
  val heartUp: Boolean? = null,
)

/** The panel a milled strip goes into, and the height and length it is milled to. */
internal data class MillTarget(val panel: String, val height: Length, val length: Length)

internal class Milled(val strip: SourceStrip, val width: Length)

/**
 * How a strip of `profile` is bevel-ripped from its blank, `perBlank` strips to a blank: the blank
 * is the milled part, and its strips are the pieces it is ripped into.
 */
internal data class BevelCut(val profile: Polygon, val bevel: BevelRip, val perBlank: Int)

/**
 * Collects a recipe's strips and steps. Identical strips share one [MilledPart], in order of first
 * appearance, as the cut list lists them; the `Mill` step comes first.
 */
internal class RecipeWriter {
  private data class Key(
    val speciesId: String,
    val width: Length,
    val height: Length,
    val length: Length,
    val laminated: Boolean,
    val bevel: BevelRip? = null,
    val perBlank: Int = 1,
  )

  private class Group {
    val strips = mutableListOf<SourceStrip>()
    val panels = LinkedHashSet<String>()
  }

  private val groups = LinkedHashMap<Key, Group>()
  private val steps = mutableListOf<Step>()
  private var nextId = 0

  fun mill(spec: StripSpec, width: Length, target: MillTarget, laminated: Boolean = false): Milled =
    milled(
      spec,
      Polygon.rect(0.0, 0.0, width.nm, target.height.nm),
      Key(spec.speciesId, width, target.height, target.length, laminated),
      target.panel,
    )

  /** A strip cut as [cut] says from a blank `width` wide and `target.height` thick. */
  fun millBevelled(spec: StripSpec, width: Length, target: MillTarget, cut: BevelCut): Milled =
    milled(
      spec,
      cut.profile,
      Key(spec.speciesId, width, target.height, target.length, false, cut.bevel, cut.perBlank),
      target.panel,
    )

  private fun milled(spec: StripSpec, profile: Polygon, key: Key, panel: String): Milled {
    val strip =
      SourceStrip(
        id = nextId++,
        speciesId = spec.speciesId,
        profile = profile,
        role = spec.role,
        woodRole = spec.woodRole,
        seedIndex = spec.seedIndex,
        laminationIndex = spec.laminationIndex,
        heartUp = spec.heartUp,
      )
    val group = groups.getOrPut(key) { Group() }
    group.strips += strip
    group.panels += panel
    return Milled(strip, key.width)
  }

  /** Records that `milled` also goes into `panel`, as a resawn blank's two halves can. */
  fun alsoIn(milled: Milled, panel: String) {
    groups.values.first { milled.strip in it.strips }.panels += panel
  }

  fun add(step: Step) {
    steps += step
  }

  /**
   * Glues `columns` side by side into panel `name`, then splits it into `names` by `groups` of
   * columns when there is more than one. A column is one strip, or the two boards of a lamination.
   */
  fun panel(
    name: String,
    columns: List<List<Milled>>,
    groups: List<IntRange>,
    names: List<String>,
  ) {
    var x = Length.ZERO
    val placements = mutableListOf<Placement>()
    val parts = columns.map { column ->
      val first = placements.size
      for (m in column) {
        placements += Placement("s${m.strip.id}", Affine2.translate(x.nm, 0.0))
        x += m.width
      }
      first until placements.size
    }
    add(Step.Glue(name, placements, ArrangeRule.PANEL))
    if (groups.size > 1) {
      val partGroups = groups.map { r -> (parts[r.first].first..parts[r.last].last).toList() }
      add(Step.Split(name, partGroups, names))
    }
  }

  fun recipe(board: String, view: View): Recipe {
    val parts = groups.map { (key, group) ->
      MilledPart(
        speciesId = key.speciesId,
        count = (group.strips.size + key.perBlank - 1) / key.perBlank,
        width = key.width,
        height = key.height,
        length = key.length,
        strips = group.strips.toList(),
        panelNames = group.panels.toList(),
        laminated = key.laminated,
        bevel = key.bevel,
      )
    }
    return Recipe(listOf(Step.Mill(parts)) + steps, board, view)
  }
}

/**
 * Split long-grain boards are left this proud of `T`, so the joint between them can be levelled.
 */
private val SPLIT_BOARD_PROUD = Length.inches(0, 1, 32)

/**
 * How thick the parts of a long-grain board `width` wide as glued are milled, to finish at
 * `thickness`: the profile's flattening allowance over it. A board too wide for the flattening tool
 * is split, and its parts are never thinner than the proud height they are joined at, however small
 * the allowance.
 */
internal fun longGrainPartHeight(thickness: Length, width: Length, profile: ShopProfile): Length {
  val limit = splitLimit(longGrainFlattening(width, profile), endGrainPanel = false, profile)
  val split = limit != null && width > limit
  val allowance = profile.edgeGrainFlattenAllowance
  return thickness + if (split) max(allowance, SPLIT_BOARD_PROUD) else allowance
}

/**
 * Flattens long-grain panel 1, made as the sub-panels `names` and milled `height` thick, to `T`,
 * then trims it to the target's width and length from `left` across; returns the board's name.
 * Split boards are flattened proud, joined, and levelled by trimming to `T`.
 */
internal fun RecipeWriter.flattenJoinAndTrim(
  names: List<String>,
  target: Dimensions,
  height: Length,
  flattening: LongGrainFlattening,
  left: Length,
): String {
  val t = target.thickness
  val flattenTo = if (names.size == 1) t else t + SPLIT_BOARD_PROUD
  for (name in names) add(Step.FlattenLongGrain(name, flattenTo, height - flattenTo, flattening))
  val board = if (names.size == 1) PANEL_1 else BOARD
  if (names.size > 1) {
    add(Step.Glue(BOARD, names.map { Placement(it, Affine2.IDENTITY) }, ArrangeRule.PANEL))
  }
  add(Step.Trim(board, Rect2(left.nm, 0.0, (left + target.width).nm, t.nm), ends = true))
  return board
}

/** Sub-panel names for each of the strips grouped by `groups`. */
internal fun panelOfEach(groups: List<IntRange>, names: List<String>): List<String> =
  groups.flatMapIndexed { g, range ->
    List(range.count()) { names[g] }
  }

internal fun writeEndGrain(board: EndGrainBoard, profile: ShopProfile): Written =
  EndGrainWriter(board, profile).write()

/**
 * Panel 1 (and brick's mortar panel) is glued, split if too wide, flattened to the row height and
 * crosscut into slices; the slices are glued into rows, flattened and trimmed at the sides.
 *
 * A slice keeps panel 1's coordinates, so a row places every sub-panel slice with one transform:
 * panel (x, y) goes to board (y + rowStart, x + rowOffset), the panel's height becoming the row's
 * length along the board. A rotated row is turned 180° in the face, so its sub-panels are listed in
 * reverse, as they lie.
 */
private class EndGrainWriter(private val board: EndGrainBoard, private val profile: ShopProfile) {
  private class Cut(val panel: String, val to: Length, val count: Int)

  private val writer = RecipeWriter()
  private val finalMethod = profile.endGrainFlattening
  private val finalAllowance = profile.finalFlattenAllowance()
  private val sliceThickness = board.actual.thickness + finalAllowance
  private val slices = board.rows.count { !it.mortar }
  private val width = board.columns.map { it.width }.sum()
  private val flattening = longGrainFlattening(width, profile)
  private val limit = splitLimit(flattening, endGrainPanel = true, profile)

  /** Rows differ by at most a nanometre, so the first (largest) one sets the strip height. */
  private val rowHeight = board.rows.first().height

  fun write(): Written {
    val groups = splitPanel(board.columns.map { it.width }, limit) ?: return noValidSplit(limit)
    val panel1 = subPanels(Cut(PANEL_1, rowHeight, slices), groups)
    val mortar = mortarPanels()
    // Every panel is glued before any is flattened, and every one flattened before any is cut.
    val cuts = panel1 + mortar
    for (cut in cuts) {
      writer.add(Step.FlattenLongGrain(cut.panel, cut.to, flattening.allowance, flattening))
    }
    for (cut in cuts) {
      val names = List(cut.count) { "${cut.panel}/$it" }
      writer.add(
        Step.Crosscut(cut.panel, cut.count, sliceThickness, profile.kerf, names, depth = cut.to),
      )
    }
    glueRows(panel1, mortar)
    return recipeWithinLimits(writer.recipe(BOARD, View.END_GRAIN_FACE), profile)
  }

  private fun panelLength(count: Int) =
    max((sliceThickness + profile.kerf) * count + profile.endTrim, profile.minPanelLength)

  private fun subPanels(panel: Cut, groups: List<IntRange>): List<Cut> {
    val names = subPanelNames(panel.panel, groups.size)
    val panelOf = panelOfEach(groups, names)
    val columns =
      board.columns.mapIndexed { i, c ->
        val target = MillTarget(panelOf[i], panel.to + flattening.allowance, panelLength(slices))
        listOf(
          writer.mill(StripSpec(c.speciesId, c.role, c.woodRole, seedIndex = i), c.width, target),
        )
      }
    writer.panel(panel.panel, columns, groups, names)
    return names.map { Cut(it, panel.to, panel.count) }
  }

  /** A single brick row has no mortar rows, so there is no mortar panel to cut. */
  private fun mortarPanels(): List<Cut> {
    val mortar = board.mortar?.takeIf { slices > 1 } ?: return emptyList()
    val widths = splitEvenly(width, limit)
    val names = subPanelNames(MORTAR_PANEL, widths.size)
    val height = mortar.width + flattening.allowance
    val boards = widths.mapIndexed { i, w ->
      val spec = StripSpec(mortar.speciesId, StripRole.MORTAR, mortar.woodRole, seedIndex = -1 - i)
      listOf(writer.mill(spec, w, MillTarget(names[i], height, panelLength(slices - 1))))
    }
    writer.panel(MORTAR_PANEL, boards, widths.indices.map { it..it }, names)
    return names.map { Cut(it, mortar.width, slices - 1) }
  }

  private fun glueRows(panel1: List<Cut>, mortar: List<Cut>) {
    val y0 = Length.ZERO - (width - board.actual.width) / 2
    var x = Length.ZERO
    var sliceRow = 0
    var mortarRow = 0
    val placements =
      board.rows.flatMap { row ->
        val cuts = if (row.mortar) mortar else if (row.rotated) panel1.reversed() else panel1
        val slice = if (row.mortar) mortarRow++ else sliceRow++
        val t = rowTransform(x, y0 + row.shift, cuts.first().to, width, row.rotated)
        x += row.height
        cuts.map { Placement("${it.panel}/$slice", t) }
      }
    writer.add(Step.Glue(BOARD, placements, board.rule))
    writer.add(Step.FlattenEndGrain(BOARD, finalMethod, finalAllowance))
    val keep = Rect2(0.0, 0.0, board.actual.length.nm, board.actual.width.nm)
    writer.add(Step.Trim(BOARD, keep, ends = false))
  }
}

/**
 * Places a slice of a panel `width` wide as a row starting `x` along the board and `y` across it:
 * panel (x, y) goes to board (y + x, x + y). `height` is the slice's extent along the board; a
 * rotated row turns 180° within it and within the panel's width.
 */
internal fun rowTransform(
  x: Length,
  y: Length,
  height: Length,
  width: Length,
  rotated: Boolean,
): Affine2 =
  if (rotated) Affine2(0.0, -1.0, -1.0, 0.0, (x + height).nm, (y + width).nm)
  else Affine2(0.0, 1.0, 1.0, 0.0, x.nm, y.nm)

/** The allowance the final flattening takes off the end-grain board. */
internal fun ShopProfile.finalFlattenAllowance(): Length =
  endGrainFlattenAllowance[endGrainFlattening] ?: panelFlattenAllowance
