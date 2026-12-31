package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.geometry.Polygon
import com.gindin.graincraft.core.recipe.ArrangeRule
import com.gindin.graincraft.core.recipe.Part
import com.gindin.graincraft.core.recipe.RecipeRun
import com.gindin.graincraft.core.recipe.Step
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.sum
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// A chevron's second generation: the slices glued as a staircase, the staircase ripped into
// columns along its length, and the columns glued along the board, every other one turned over and
// each slid so its stripes meet its neighbour's. Every measurement that comes from the angle is
// shown to the 64th with its decimal.

/** One part as it lies in a glue-up, its corners in inches. */
internal data class FacePart(
  val speciesId: String,
  val points: List<Pair<Double, Double>>,
  val hatched: Boolean = false,
)

/**
 * Slices glued as a staircase: `rows` rows, each one slice of every one of `panels`, and each
 * `shift` across from the row before; `rowHeight` deep and `width` wide. `periods` is how many
 * stripe periods the shift is, when the design says, and `angleDegrees` the angle the stripes make
 * with the staircase. `parts` lie as glued, x across and y up the rows.
 */
internal class Staircase(
  val name: String,
  val panels: List<GuidePanel>,
  val rows: Int,
  val shift: Length,
  val rowHeight: Length,
  val width: Length,
  val periods: Int?,
  val angleDegrees: Int,
  val parts: List<FacePart>,
)

/**
 * A staircase ripped along its length into columns `widths` wide, `depth` deep, by `lines` (each a
 * pair of end points in the staircase's inches, the jointing cut first).
 */
internal class ColumnRip(
  val staircase: Staircase,
  val widths: List<Length>,
  val depth: Length,
  val lines: List<Pair<Pair<Double, Double>, Pair<Double, Double>>>,
)

/**
 * Columns glued side by side into a block `length × width`; `turned` says which are turned over,
 * and `slides` how far each slides from the line of the first ends' tips. `parts` lie as glued, x
 * along the board and y across it, a turned column's hatched.
 */
internal class ColumnGlue(
  val turned: List<Boolean>,
  val slides: List<Length>,
  val length: Length,
  val width: Length,
  val parts: List<FacePart>,
)

private const val DEGREES_PER_HALF_TURN = 180.0

private val Double.inches: Double
  get() = this / Length.NM_PER_INCH

private fun Polygon.inches(): List<Pair<Double, Double>> = points.map { it.x.inches to it.y.inches }

/** Reads a chevron's staircase, its rip and the column glue-up from a recipe run. */
internal class ChevronPieces(private val run: RecipeRun) {
  private val staircases = HashMap<String, Staircase>()

  /** The size of each glue-up of columns, whose ragged ends a trim cuts square. */
  private val ragged = HashMap<String, Pair<Length, Length>>()

  /**
   * The stage for [step] when it is one of a chevron's own, else null: the staircase glue-up, its
   * flattening on both faces and its rip, and the columns' glue-up and their trim. [cutOf] gives
   * the slice a crosscut named.
   */
  fun stage(g: GuideContext, step: Step, cutOf: (String) -> Cut): Stage? =
    when {
      step is Step.Glue && step.rule == ArrangeRule.STAIRCASE ->
        glueStaircase(g, staircase(g, step, step.placements.map { cutOf(it.assembly) }))
      step is Step.Glue && step.rule == ArrangeRule.COLUMNS_MIRRORED_AND_SLID -> {
        val columns = columns(step)
        ragged[step.into] = columns.length to columns.width
        glueColumns(g, columns)
      }
      step is Step.FlattenEndGrain && step.bothFaces -> {
        val board =
          FirstBoard(
            "panel ${step.assembly} (the staircase)",
            run.assemblies.getValue(step.assembly).length,
          )
        flattenBoard(g, step.method, step.allowance, board)
      }
      step is Step.RipAssembly && step.from in staircases -> ripColumns(g, rip(step))
      step is Step.Trim && step.assembly in ragged -> {
        val (length, width) = ragged.getValue(step.assembly)
        val sides = SideTrim.even(width, g.design.finished.width)
        trim(g, TrimCut(step.ends, length, sides, Length(step.keep.x0.roundToLong())))
      }
      else -> null
    }

  /** `cuts` are the slices each placement takes, as the crosscuts named them. */
  private fun staircase(g: GuideContext, glue: Step.Glue, cuts: List<Cut>): Staircase {
    val rows = rowsOf(glue)
    val panels = cuts.map { it.panel }.distinct()
    val first = glue.placements[rows.first().first()].transform
    val second = rows.getOrNull(1)?.let { glue.placements[it.first()].transform } ?: first
    val shift = Length((second.tx - first.tx).roundToLong())
    val rowHeight = cuts.first().depth
    val period = (g.design.pattern as? PatternSpec.Chevron)?.strips?.map { it.width }?.sum()
    val angle = atan2(shift.nanometres.toDouble(), rowHeight.nanometres.toDouble())
    val parts =
      run.assemblies.getValue(glue.into).parts.map {
        FacePart(it.strip.speciesId, it.shape.inches())
      }
    val staircase =
      Staircase(
        name = glue.into,
        panels = panels,
        rows = rows.size,
        shift = shift,
        rowHeight = rowHeight,
        width = panels.map { it.width }.sum(),
        periods = period?.let { (shift.nanometres / it.nanometres).toInt() },
        angleDegrees = (angle * DEGREES_PER_HALF_TURN / PI).roundToInt(),
        parts = parts,
      )
    staircases[glue.into] = staircase
    return staircase
  }

  /** Each column is as wide as the lines either side of it are apart, less a kerf. */
  private fun rip(step: Step.RipAssembly): ColumnRip {
    val staircase = staircases.getValue(step.from)
    val d = step.lines.first().direction
    val size = hypot(d.x, d.y)
    val offsets = step.lines.map { (-d.y * it.point.x + d.x * it.point.y) / size }
    val widths = offsets.zipWithNext { a, b ->
      Length((b - a - step.kerf.nanometres).roundToLong())
    }
    val ys = staircase.parts.flatMap { p -> p.points.map { it.second * Length.NM_PER_INCH } }
    val low = ys.min()
    val high = ys.max()
    val lines =
      step.lines.map { line ->
        fun at(y: Double): Pair<Double, Double> {
          val t = (y - line.point.y) / line.direction.y
          return (line.point.x + t * line.direction.x).inches to y.inches
        }
        at(low) to at(high)
      }
    return ColumnRip(staircase, widths, step.depth, lines)
  }

  private fun columns(glue: Step.Glue): ColumnGlue {
    val parts =
      glue.placements.flatMap { p ->
        run.assemblies.getValue(p.assembly).parts.map { part: Part ->
          val shape = part.shape.transformed(p.transform)
          FacePart(part.strip.speciesId, shape.inches(), hatched = p.transform.mirrored)
        }
      }
    val xs = parts.flatMap { p -> p.points.map { it.first } }
    val ys = parts.flatMap { p -> p.points.map { it.second } }
    return ColumnGlue(
      turned = glue.placements.map { it.transform.mirrored },
      slides = glue.slides,
      length = Length.inchesApprox(xs.max() - xs.min()),
      width = Length.inchesApprox(ys.max() - ys.min()),
      parts = parts,
    )
  }
}

internal fun glueStaircase(g: GuideContext, s: Staircase): Stage {
  val from = s.panels.map { it.parent }.distinct()
  val steps =
    mutableListOf(
      "Panel ${s.name} is glued from the slices of ${panelsOf(from)}.",
      "Turn every slice a quarter turn so its end grain faces up.",
    )
  if (s.panels.size > 1) {
    steps +=
      "Make each row from one slice of each sub-panel, side by side in order: " +
        "${joinAnd(s.panels.map { it.name })}."
  }
  val periods = s.periods?.let { "That is ${plural(it, "stripe period")}, and it" } ?: "It"
  steps +=
    "Lay the ${s.rows} rows as a staircase: each row shifted ${g.fp(s.shift)} across from the " +
      "one before, always the same way, so every stripe runs straight on from row to row. " +
      "$periods sets the stripes at ${s.angleDegrees}° to the staircase."
  steps += "Each row is ${g.fp(s.rowHeight)} deep and ${g.fp(s.width)} wide."
  steps +=
    "Glue the rows into panel ${s.name}, the staircase. Its stepped edges come off when it is " +
      "ripped into columns."
  steps += "This uses up ${panelsOf(from)}'s slices."
  val callouts =
    listOf(
      Callout(
        CalloutKind.TIP,
        "Cut a spacer block ${g.fp(s.shift)} wide and set each row's shift against it, so small " +
          "errors don't add up from row to row.",
      ),
      Callout(
        CalloutKind.TIP,
        "Dry-fit and number the rows first. End grain soaks up glue, so spread it on both faces.",
      ),
    )
  return stage(
    StageKind.ARRANGE_AND_GLUE,
    "Glue up the staircase",
    steps,
    callouts,
    staircaseDiagram(g, s, emptyList()),
  )
}

/** The fence is set for the outer columns, which are wider for trimming, then for the rest. */
internal fun ripColumns(g: GuideContext, rip: ColumnRip): Stage {
  val count = rip.widths.size
  val outer = rip.widths.first()
  val inner = rip.widths.getOrElse(1) { outer }
  val label = "panel ${rip.staircase.name}"
  val steps =
    listOf(
      "Wait until the glue has cured fully, as the glue's label says, before ripping: a joint " +
        "that is still soft can open under the blade.",
      "Joint one stepped edge of $label straight along the staircase, with a sled or a " +
        "straightedge jig, cutting just inside the corners of the steps.",
      "Set the rip fence ${g.fp(outer)} from the blade, raise the blade just over " +
        "${g.f(rip.depth)}, and rip column 1 off the jointed edge.",
    ) +
      listOfNotNull(
        if (count > 2) {
          "Reset the fence to ${g.fp(inner)} and rip columns 2 to ${count - 1}."
        } else null,
        "Set the fence to ${g.fp(rip.widths.last())} again and rip column $count, leaving the " +
          "other stepped edge as waste.",
        "Every cut runs along the staircase, parallel to the jointed edge, so each is an " +
          "ordinary rip against the fence.",
        "Number the columns in the order they come off the saw, and mark their top faces.",
        "This uses up $label, the staircase: its columns are glued along the board next.",
      )
  val callouts =
    listOf(
      Callout(
        CalloutKind.WARNING,
        "Use the riving knife and a push stick, and never trap a column between blade and fence " +
          "with your hand: a narrow piece kicks back hard.",
      ),
    )
  return stage(
    StageKind.RIP_ASSEMBLY,
    "Rip $label into columns",
    steps,
    callouts,
    staircaseDiagram(g, rip.staircase, rip.lines),
  )
}

internal fun glueColumns(g: GuideContext, c: ColumnGlue): Stage {
  val steps =
    mutableListOf<StageStep>(
      StageStep.Text(
        "Turn each column to run along the board, and lay them side by side in the order they " +
          "were ripped.",
      ),
    )
  if (c.turned.any { it }) {
    steps +=
      StageStep.Text(
        "Turn every other column (columns 2, 4, 6, …) over, top face down, so its stripes " +
          "slope the other way and meet its neighbours' in V's.",
      )
  }
  steps += slideStep(g, c.slides)
  steps +=
    StageStep.Text(
      "Check every seam before the glue grabs: the stripes either side should meet in a point.",
    )
  steps +=
    StageStep.Text(
      "Glue the columns into a block ${g.f(c.length)} long and ${g.f(c.width)} wide; the ends " +
        "and sides are trimmed later.",
    )
  val callouts =
    listOf(
      Callout(
        CalloutKind.TIP,
        "Dry-fit and mark each column's slide on its neighbour first. End grain soaks up glue, so " +
          "spread it on both faces.",
      ),
      Callout(
        CalloutKind.TIP,
        "Clamp across the columns and lightly along them, checking that the block stays flat.",
      ),
    )
  return stage(
    StageKind.ARRANGE_AND_GLUE,
    "Arrange and glue the columns",
    steps,
    callouts,
    columnsDiagram(g, c),
  )
}

/** The slide of each column after the first: a table, or a sentence when there is one slide. */
private fun slideStep(g: GuideContext, columnSlides: List<Length>): StageStep {
  val slides = columnSlides.withIndex().drop(1)
  return if (slides.size == 1) {
    StageStep.Text(
      "Column 1 stays put. Line up the tips of the columns' first ends, then slide column 2 " +
        "along its length, away from those ends, by ${g.fp(slides.single().value)}, so its " +
        "first stripe meets column 1's at the seam.",
    )
  } else {
    StageStep.Table(
      "Column 1 stays put. Line up the tips of the columns' first ends, then slide each " +
        "along its length, away from those ends, so its first stripe meets the column " +
        "before's at the seam:",
      listOf("Column", "Slide"),
      slides.map { (i, slide) -> listOf("${i + 1}", g.fp(slide)) },
    )
  }
}
