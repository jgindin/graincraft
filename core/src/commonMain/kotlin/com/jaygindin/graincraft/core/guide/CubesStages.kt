package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.BevelRip
import com.jaygindin.graincraft.core.recipe.MilledPart
import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.shop.FlatteningTool
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.tan

// Tumbling cubes' own stages: the blanks bevel-ripped into parallelograms and triangles, and the
// band glued from them. Every measurement that comes from the angle is shown to the 64th with its
// decimal.

/**
 * A blank bevel-ripped into strips: `count` blanks of [part], each giving `perBlank` strips, the
 * blade tilted as its [bevel] says.
 */
internal class BevelBlank(val part: MilledPart, val bevel: BevelRip) {
  val perBlank: Int
    get() = part.strips.size / part.count

  private val radians: Double
    get() = bevel.tiltDegrees * PI / DEGREES_PER_HALF_TURN

  /**
   * The first cut's offcut on the far end's table face, the strips coming off the far side of a
   * blade tilted away from the fence: the thickness times the tilt's tangent.
   */
  val offcut: Length
    get() = Length((part.height.nanometres * tan(radians)).roundToLong())

  /** A strip's sloping side, from face to face: the thickness over the tilt's cosine. */
  val side: Length
    get() = Length((part.height.nanometres / cos(radians)).roundToLong())

  /** A kerf measured along the blank's face, square to the tilted blade. */
  fun kerfAlong(kerf: Length): Double = kerf.nanometres / cos(radians)

  /**
   * What the last cut leaves against the fence on the table face: the blank less the far end's
   * offcut, a fence advance per strip and the first cut's kerf.
   */
  fun remnant(kerf: Length): Length =
    part.width - offcut - bevel.fenceAdvance * perBlank - Length(kerfAlong(kerf).roundToLong())
}

/** One sub-panel of a band: periods `periods` (from 1), and its pieces as glued, in inches. */
internal class SubBand(
  val panel: GuidePanel,
  val periods: IntRange,
  val extra: Boolean,
  val pieces: List<FacePart>,
)

/**
 * A tumbling cubes band glued from bevelled pieces, `height` tall: its sub-panels in order, the
 * flattening tool they are split for, and the top, left and right woods.
 */
internal class Band(
  val name: String,
  val subs: List<SubBand>,
  val height: Length,
  val tool: FlatteningTool?,
  val top: String,
  val left: String,
  val right: String,
)

private const val DEGREES_PER_HALF_TURN = 180.0

/** Each period holds a left and a right parallelogram, a down triangle and an up triangle. */
private const val PIECES_PER_PERIOD = 4

/** Reads a tumbling cubes build's bevel rips and band glue-up from a recipe run. */
internal class CubesPieces(private val run: RecipeRun) {
  private val bevelled: Map<String, MilledPart> =
    run.recipe.steps
      .filterIsInstance<Step.Mill>()
      .flatMap { m -> m.parts.filter { it.bevel != null } }
      .flatMap { p -> p.strips.map { "s${it.id}" to p } }
      .toMap()

  /**
   * The stage for [steps] when they are a cubes build's own, else null: the milling's bevel rips,
   * and the glue-up of bevelled pieces (with its split) as the band. [register] is told of every
   * sub-panel of the band, so the stages after it find the panels by name.
   */
  fun stage(g: GuideContext, steps: List<Step>, register: (GuidePanel) -> Unit): Stage? {
    val first = steps.first()
    return when {
      first is Step.Mill && first.parts.any { it.bevel != null } ->
        ripBevels(g, first.parts.mapNotNull { p -> p.bevel?.let { BevelBlank(p, it) } })
      first is Step.Glue &&
        first.rule == ArrangeRule.PANEL &&
        first.placements.any { it.assembly in bevelled } -> {
        val band = band(first, steps.filterIsInstance<Step.Split>().firstOrNull())
        band.subs.forEach { register(it.panel) }
        glueBand(g, band)
      }
      else -> null
    }
  }

  /**
   * The band's pieces lie as the builder glues them: the extra up triangle first, then each
   * period's left and right parallelograms, down triangle and up triangle.
   */
  private fun band(glue: Step.Glue, split: Step.Split?): Band {
    val parts = run.assemblies.getValue(glue.into).parts
    val groups = split?.groups ?: listOf(parts.indices.toList())
    val names = split?.names ?: listOf(glue.into)
    val ys = parts.flatMap { p -> p.shape.points.map { it.y } }
    val height = Length((ys.max() - ys.min()).roundToLong())
    val length = bevelled.getValue(glue.placements.first().assembly).length
    val subs =
      groups.zip(names) { group, name ->
        val pieces = group.map { i ->
          FacePart(
            parts[i].strip.speciesId,
            parts[i].shape.points.map { it.x.inches to it.y.inches },
          )
        }
        val xs = group.flatMap { i -> parts[i].shape.points.map { it.x } }
        val width = Length((xs.max() - xs.min()).roundToLong())
        val panel =
          GuidePanel(
            name,
            mortar = false,
            strips = pieces.map { GuideStrip(it.speciesId, Length.ZERO) },
            millHeight = height,
            length = length,
            parent = glue.into,
            overallWidth = width,
          )
        val first = group.first()
        val from = if (first == 0) 1 else (first - 1) / PIECES_PER_PERIOD + 1
        SubBand(panel, from..group.last() / PIECES_PER_PERIOD, first == 0, pieces)
      }
    val flatten = run.recipe.steps.filterIsInstance<Step.FlattenLongGrain>()
    return Band(
      name = glue.into,
      subs = subs,
      height = height,
      tool = flatten.firstOrNull { it.panel == names.first() }?.tool?.tool,
      top = parts[0].strip.speciesId,
      left = parts[1].strip.speciesId,
      right = parts[2].strip.speciesId,
    )
  }
}

private val Double.inches: Double
  get() = this / Length.NM_PER_INCH

/** "a Black Walnut", "an American Cherry". */
private fun withArticle(name: String): String =
  if (name.first().lowercaseChar() in "aeiou") "an $name" else "a $name"

/**
 * The parallelogram blanks are ripped first, then the triangle blanks are bevelled on edge. The
 * closing check catches a fence that is a little off, which every strip of the band adds up.
 */
internal fun ripBevels(g: GuideContext, blanks: List<BevelBlank>): Stage {
  val flat = blanks.filter { !it.bevel.stockOnEdge }
  val onEdge = blanks.filter { it.bevel.stockOnEdge }
  val tilt = blanks.first().bevel.tiltDegrees.roundToInt()
  val steps =
    mutableListOf(
      "Tilt the blade $tilt° from square for every cut in this stage, and check the angle on a " +
        "test cut in scrap first.",
    )
  for (b in flat) {
    val which =
      if (b.part.count == 1) "the ${g.name(b.part.speciesId)} blank"
      else "each of the ${b.part.count} ${g.name(b.part.speciesId)} blanks"
    steps +=
      "Rip $which into ${b.perBlank} strips, with the blade tilted away from the fence so each " +
        "strip comes off the far side of the blade: set the fence so the first cut takes an " +
        "offcut ${g.fp(b.offcut)} wide off the far end of the face on the table, then move the " +
        "fence ${g.fp(b.bevel.fenceAdvance)} closer to the blade for each strip. The last cut " +
        "leaves ${g.fp(b.remnant(g.profile.kerf))} against the fence on the table face. Each " +
        "strip is a rhombus ${g.fp(b.side)} on a side."
  }
  val period = onEdge.firstOrNull()?.part?.width
  val strips = flat.firstOrNull()?.perBlank
  if (period != null && strips != null) {
    steps +=
      "After $strips strips, the band should measure ${g.fp(period * strips)}; set the fence " +
        "from a test strip."
  }
  for (b in onEdge) {
    steps +=
      "Bevel each of the ${b.part.count} ${g.name(b.part.speciesId)} blanks into a triangle: " +
        "stand it on edge, base face against the fence, with the blade tilted away from the " +
        "fence, and set the fence so the blade meets the table ${g.fp(b.bevel.fenceAdvance)} " +
        "from it. The cut runs from there to the middle of the far face. Turn the blank onto its " +
        "other edge, base face still against the fence, and cut the second bevel the same way; " +
        "the two meet in a ridge along the middle."
  }
  val callouts =
    listOf(
      Callout(
        CalloutKind.WARNING,
        "Use the riving knife, a featherboard and a push stick, and tilt the blade away from the " +
          "fence so the offcut falls free rather than kicking back.",
      ),
      Callout(
        CalloutKind.TIP,
        "Glue a test band of two periods from scrap first: if the pieces don't close up, adjust " +
          "the tilt before cutting the good wood.",
      ),
    )
  return stage(
    StageKind.RIP_BEVELS,
    "Bevel-rip the strips",
    steps,
    callouts,
    bevelRipDiagram(g, flat.firstOrNull(), onEdge.firstOrNull()),
  )
}

/** The band's pieces nest along zigzags, so each sub-panel is measured at its widest. */
internal fun glueBand(g: GuideContext, band: Band): Stage {
  val steps = mutableListOf<String>()
  if (band.subs.size > 1) {
    val tool = band.tool?.let { "the ${g.tool(it)} and " } ?: ""
    steps +=
      "The band, panel ${band.name}, is made as ${band.subs.size} sub-panels " +
        "(${joinAnd(band.subs.map { it.panel.name })}), each narrow enough for ${tool}the " +
        "crosscut. They meet along a zigzag of piece edges: up the side of an up triangle, then " +
        "between a right and a left parallelogram."
  }
  steps +=
    "Lay the pieces out on a flat surface, period by period from left to right: on the bases of " +
      "${g.name(band.top)} up triangles stand ${withArticle(g.name(band.left))} left " +
      "parallelogram and ${withArticle(g.name(band.right))} right parallelogram, glued along " +
      "their upright faces, with ${withArticle(g.name(band.top))} down triangle in the V between " +
      "their tops."
  val pieces = if (band.subs.size > 1) "each sub-panel's pieces" else "the band's pieces"
  steps += "Dry-fit $pieces, period by period, with the clamps set, before you spread any glue."
  for (sub in band.subs) {
    val extra = if (sub.extra) ", with the extra up triangle at its start" else ""
    steps +=
      "Glue up ${g.label(sub.panel)} from periods ${sub.periods.first} to ${sub.periods.last}" +
        "$extra: ${plural(sub.pieces.size, "piece")}, ${g.fp(sub.panel.width)} across at its " +
        "widest."
  }
  steps +=
    "The band stands ${g.f(band.height)} tall, and every piece is " +
      "${g.f(band.subs.first().panel.length)} long."
  steps +=
    "Clamp with even pressure until glue beads along every joint, and let it cure as the " +
      "glue's label says."
  val tip =
    Callout(
      CalloutKind.TIP,
      "Glue against a straight batten along the triangles' bases, and clamp down onto the bench " +
        "with cauls as well as across: the sloping joints slide under clamp pressure.",
    )
  return stage(StageKind.GLUE_PANELS, "Glue up the band", steps, listOf(tip), bandDiagram(g, band))
}
