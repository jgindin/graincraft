package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.layout.Piece
import com.jaygindin.graincraft.core.layout.layoutOf
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Assembly
import com.jaygindin.graincraft.core.recipe.MilledPart
import com.jaygindin.graincraft.core.recipe.Part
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
 * Reads a recipe's steps after milling as stages. Consecutive panel glue-ups of milled strips and
 * their splits are one stage, consecutive long-grain flattens another (with any glue-up of the
 * flattened panels edge to edge), consecutive crosscuts a third and consecutive rips a fourth;
 * every other step, a glue-up of ripped pieces among them, is a stage of its own.
 *
 * Panels are followed by name as the steps make them, so each stage describes the panels, slices
 * and glue-ups its own steps work on.
 */
internal class RecipeStages(private val run: RecipeRun) {
  private val recipe = run.recipe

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

  /** The panel each sub-panel was split from. */
  private val parents = HashMap<String, String>()
  private val flattenings =
    recipe.steps.filterIsInstance<Step.FlattenLongGrain>().associateBy { it.panel }
  private val slices = HashMap<String, Cut>()
  private val crosscutFrom = recipe.steps.filterIsInstance<Step.Crosscut>().map { it.from }.toSet()
  private val pieces = RippedPieces(run)
  private val chevron = ChevronPieces(run)
  private val cubes = CubesPieces(run)

  /** Glue-ups of bands shifted half a period, whose sides are ragged where they are trimmed. */
  private val banded = HashSet<String>()

  /** The length and width of each glue-up a trim may cut down. */
  private val sizes = HashMap<String, Pair<Length, Length>>()

  /** Records a panel a pattern's own stages make, so later stages find it and its size by name. */
  private val register: (GuidePanel) -> Unit = { panel ->
    panels[panel.name] = panel
    sizes[panel.name] = panel.length to panel.width
  }

  /** The glue-ups that open a resawn board like a book. */
  private val books =
    recipe.steps
      .filterIsInstance<Step.Glue>()
      .filter { it.rule == ArrangeRule.BOOK_OPENED }
      .map { it.into }
      .toSet()

  private val bookReader =
    BookReader(
      partOf = { milled[it]?.part },
      toolOf = { checkNotNull(flattenings[it]) { "$it is never flattened" }.tool.tool },
      register = register,
    )

  fun stages(g: GuideContext): List<Stage> {
    val runs = mutableListOf<MutableList<Step>>()
    var last: StageKind? = null
    for (step in recipe.steps) {
      val kind = kindOf(step) ?: continue
      if (kind == last && kind in GROUPED) runs.last() += step else runs += mutableListOf(step)
      last = kind
    }
    // A chevron's and tumbling cubes' own steps read as their own stages, a resaw as two; every
    // other step as any pattern's.
    return runs.flatMap {
      val first = it.first()
      when {
        first is Step.Resaw -> bookReader.resawStages(g, first)
        first is Step.Glue && first.rule == ArrangeRule.BOOK_OPENED ->
          listOf(bookReader.openTheBook(g, it))
        else ->
          listOfNotNull(
            chevron.stage(g, first, slices::getValue)
              ?: cubes.stage(g, it, register)
              ?: stage(g, it),
          )
      }
    }
  }

  /**
   * Null for the steps the build-and-mill stage covers, which is all of the milling unless blanks
   * are bevel-ripped. A split of a book glue-up is part of it, as a split panel's is of its own.
   */
  private fun kindOf(step: Step): StageKind? =
    when (step) {
      is Step.Mill -> if (step.parts.any { it.bevel != null }) StageKind.RIP_BEVELS else null
      is Step.Glue -> glueKind(step, flattenings.keys)
      is Step.Split -> if (step.panel in books) StageKind.OPEN_THE_BOOK else StageKind.GLUE_PANELS
      is Step.Resaw -> StageKind.RESAW
      is Step.FlattenLongGrain -> StageKind.FLATTEN_PANELS
      is Step.Crosscut -> StageKind.CROSSCUT
      is Step.RipAssembly -> StageKind.RIP_ASSEMBLY
      is Step.FlattenEndGrain -> StageKind.FLATTEN_BOARD
      is Step.Trim -> StageKind.TRIM
    }

  private fun stage(g: GuideContext, steps: List<Step>): Stage? =
    when (val first = steps.first()) {
      is Step.Glue ->
        when {
          kindOf(first) == StageKind.GLUE_PANELS &&
            first.placements.any { it.assembly !in milled } -> {
            val sticks = pieces.glued(first, steps.filterIsInstance<Step.Split>())
            // Panel 2 and its sub-panels are crosscut like any panel, so later stages find them
            // by name.
            val made = listOf(sticks.panel) + sticks.subPanels
            panels += made.associateBy { it.name }
            sizes += made.associate { it.name to (it.length to it.width) }
            glueSticks(g, sticks)
          }
          kindOf(first) == StageKind.GLUE_PANELS -> gluePanels(g, steps)
          kindOf(first) == StageKind.ARRANGE_AND_GLUE -> arrangeAndGlue(g, arrangement(g, first))
          else -> flattenPanels(g, steps)
        }
      is Step.Split -> gluePanels(g, steps)
      is Step.FlattenLongGrain -> flattenPanels(g, steps)
      is Step.Crosscut -> crosscut(g, steps.filterIsInstance<Step.Crosscut>().map(::cut))
      is Step.FlattenEndGrain -> flattenBoard(g, first.method, first.allowance)
      is Step.Trim -> {
        val (length, width) = checkNotNull(sizes[first.assembly]) { "no ${first.assembly}" }
        trim(g, TrimCut(first.ends, length, width, raggedSides = first.assembly in banded))
      }
      is Step.RipAssembly ->
        ripSticks(
          g,
          steps.filterIsInstance<Step.RipAssembly>().map {
            pieces.rip(it, panels.getValue(it.from))
          },
        )
      is Step.Mill,
      is Step.Resaw -> null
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
            parents[name] = step.panel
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
    val crosscut = made.any { it.name in crosscutFrom }
    return gluePanels(g, made, flattenings[first.name]?.tool?.tool, crosscut)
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
        columns += GuideStrip(m.strip.speciesId, m.part.width, m.strip.heartUp)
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
        parent = parents[name] ?: name,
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
    val painted = glue.rule == ArrangeRule.PAINTED_ROWS
    val bands = glue.rule == ArrangeRule.BANDS_SHIFTED_HALF
    val rows = if (painted) rowsOf(glue) else emptyList()
    // A painted row is one panel's slices, so the block is as wide as one row. Shifted bands nest
    // along zigzags, so their block is as wide as the rows reach.
    val width =
      when {
        painted -> rows.first().map { cuts[it].panel.width }.sum()
        bands -> null
        else -> panel1.map { it.width }.sum()
      }
    if (bands) banded += glue.into
    val (size, pieces) = glueUp(g, glue, width)
    val (length, across) = size
    sizes[glue.into] = size
    return Arrangement(
      rule = glue.rule,
      panels = panel1,
      mortar = used.filter { it.mortar },
      rows = if (painted) rows.size else cuts.first { !it.panel.mortar }.count,
      shift = shift(glue, cuts, panel1.first()),
      length = length,
      width = across,
      pieces = pieces,
      painted = if (painted) panelRows(glue, cuts, rows) else emptyList(),
      drawn =
        if (glue.rule == ArrangeRule.RANDOM_FLIPS_AND_SHIFTS) {
          rowDraws(glue, across, g.design.finished.width)
        } else emptyList(),
    )
  }

  /** How far the second row of `panel`'s slices lies across from the first. */
  private fun shift(glue: Step.Glue, cuts: List<Cut>, panel: GuidePanel): Length {
    val rows = glue.placements.filterIndexed { i, _ -> cuts[i].panel == panel }
    if (rows.size < 2) return Length.ZERO
    return Length(abs(rows[1].transform.ty - rows[0].transform.ty).roundToLong())
  }

  /**
   * The glue-up's length and width and its pieces from above, before the sides are trimmed: the
   * slices the run cut, placed as the glue-up places them, which later steps leave as they are. The
   * glue-up is moved so its first row's band starts at the origin, then laid out at `width` across
   * as the board of the steps so far, so rows shifted past that band show ragged where they are cut
   * off; a null `width` is as wide as the rows reach.
   */
  private fun glueUp(
    g: GuideContext,
    glue: Step.Glue,
    width: Length?,
  ): Pair<Pair<Length, Length>, List<Piece>> {
    val placed =
      glue.placements.flatMap { p ->
        run.assemblies.getValue(p.assembly).parts.map { it.moved(p.transform) }
      }
    val bounds = placed.map { it.shape.bounds() }
    val x0 = bounds.minOf { it.x0 }
    val y0 = bounds.minOf { it.y0 }
    val length = Length((bounds.maxOf { it.x1 } - x0).roundToLong())
    val across = width ?: Length((bounds.maxOf { it.y1 } - y0).roundToLong())
    val toOrigin = Affine2.translate(-x0, -y0)
    val glued = Assembly(glue.into, placed.map { it.moved(toOrigin) }, length)
    val steps = recipe.steps.take(recipe.steps.indexOf(glue) + 1)
    val laidOut =
      RecipeRun(
        recipe.copy(steps = steps, board = glue.into),
        run.assemblies + (glue.into to glued),
      )
    val size = Dimensions(length, across, g.design.finished.thickness)
    // The layout lists rows in order along the length, each from one side across, as they are
    // glued.
    return (length to across) to layoutOf(laidOut, size).pieces
  }

  private fun Part.moved(t: Affine2) = copy(shape = shape.transformed(t), fromStrip = t * fromStrip)

  private companion object {
    /**
     * A book glue-up opens resawn halves; a panel glue-up joins flattened panels edge to edge only
     * when every one it places was flattened; glue-ups of milled strips, and of sticks (turned or
     * not) ripped from a panel, are panels of their own.
     */
    fun glueKind(step: Step.Glue, flattened: Set<String>): StageKind =
      when {
        step.rule == ArrangeRule.BOOK_OPENED -> StageKind.OPEN_THE_BOOK
        step.rule == ArrangeRule.STICKS_ALTERNATE_TURNED -> StageKind.GLUE_PANELS
        step.rule != ArrangeRule.PANEL -> StageKind.ARRANGE_AND_GLUE
        step.placements.all { it.assembly in flattened } -> StageKind.FLATTEN_PANELS
        else -> StageKind.GLUE_PANELS
      }

    val GROUPED =
      setOf(
        StageKind.GLUE_PANELS,
        StageKind.FLATTEN_PANELS,
        StageKind.CROSSCUT,
        StageKind.RIP_ASSEMBLY,
        StageKind.OPEN_THE_BOOK,
      )
  }
}
