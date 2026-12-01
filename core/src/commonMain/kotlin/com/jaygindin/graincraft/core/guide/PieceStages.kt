package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.abs
import kotlin.math.roundToLong

// The second generation of a two-generation build: a panel ripped into sticks, and the sticks glued
// up again, turned or not, into a panel that is crosscut like any other.

/**
 * `count` pieces `width × depth`, ripped from a panel flattened to `depth` and glued into the panel
 * `into`, when the pieces are glued at all.
 */
internal data class Rip(
  val panel: GuidePanel,
  val count: Int,
  val width: Length,
  val depth: Length,
  val into: String?,
)

/** One part of a glue-up of sticks as it lies, in inches across and through the glue-up. */
internal data class StickFace(
  val speciesId: String,
  val x0: Double,
  val y0: Double,
  val x1: Double,
  val y1: Double,
  val turned: Boolean,
)

/**
 * Pieces ripped from the panels `from`, glued side by side into `panel`, one strip of `panel` per
 * piece; `turned` says which pieces are turned about their length, and `faces` draw the result.
 * `subPanels` are what `panel` is glued as when it is split for the crosscut, in order, and are
 * empty when it is not. `fromPanels` are the panels the pieces were ripped from, as they were made
 * before any split.
 */
internal class StickGlue(
  val panel: GuidePanel,
  val from: List<String>,
  val turned: List<Boolean>,
  val faces: List<StickFace>,
  val subPanels: List<GuidePanel>,
  val fromPanels: List<String>,
)

/** Between a quarter turn's 0 and an upright strip's 1 in a transform's first entry. */
private const val HALF = 0.5

private val Double.inches: Double
  get() = this / Length.NM_PER_INCH

/** Reads rips and the glue-ups of the pieces they make from a recipe run. */
internal class RippedPieces(private val run: RecipeRun) {
  /** The panel each ripped piece was ripped from. */
  private val rippedFrom = HashMap<String, String>()

  /** The panel, before any split, that each ripped piece was ripped from. */
  private val rippedFromPanel = HashMap<String, String>()

  /** `panel` is the one [step] rips; every piece is as wide as the first. */
  fun rip(step: Step.RipAssembly, panel: GuidePanel): Rip {
    for (name in step.names) {
      rippedFrom[name] = step.from
      rippedFromPanel[name] = panel.parent
    }
    val first = run.assemblies.getValue(step.names.first()).parts.map { it.shape.bounds() }
    val width = Length((first.maxOf { it.x1 } - first.minOf { it.x0 }).roundToLong())
    val glue =
      run.recipe.steps.filterIsInstance<Step.Glue>().firstOrNull { g ->
        g.placements.any { it.assembly in step.names }
      }
    return Rip(panel, step.names.size, width, step.depth, glue?.into)
  }

  /**
   * The glue-up as a panel with one strip per piece, as wide as the piece lies across it, and its
   * parts as they lie. A turned part is one whose strip no longer stands upright: a quarter turn
   * has 0 where an upright strip has 1.
   */
  fun glued(glue: Step.Glue, splits: List<Step.Split>): StickGlue {
    val glued = run.assemblies.getValue(glue.into)
    val strips =
      glue.placements.map { p ->
        val parts = run.assemblies.getValue(p.assembly).parts
        val placed = parts.map { it.shape.transformed(p.transform).bounds() }
        val across = placed.maxOf { it.x1 } - placed.minOf { it.x0 }
        GuideStrip(parts.first().strip.speciesId, Length(across.roundToLong()))
      }
    val bounds = glued.parts.map { it.shape.bounds() }
    val height = Length((bounds.maxOf { it.y1 } - bounds.minOf { it.y0 }).roundToLong())
    val faces =
      glued.parts.map { part ->
        val b = part.shape.bounds()
        val turned = abs(part.fromStrip.a) < HALF
        StickFace(part.strip.speciesId, b.x0.inches, b.y0.inches, b.x1.inches, b.y1.inches, turned)
      }
    // The piece each of the glue-up's parts came from, so a split's part groups map to pieces.
    val owners =
      glue.placements.flatMapIndexed { i, p ->
        List(run.assemblies.getValue(p.assembly).parts.size) { i }
      }
    val subPanels =
      splits
        .filter { it.panel == glue.into }
        .flatMap { split ->
          split.names.zip(split.groups).map { (name, group) ->
            val pieces = group.map { owners[it] }.distinct()
            GuidePanel(
              name,
              mortar = false,
              pieces.map { strips[it] },
              height,
              glued.length,
              parent = glue.into,
            )
          }
        }
    return StickGlue(
      panel = GuidePanel(glue.into, mortar = false, strips, height, glued.length),
      subPanels = subPanels,
      from = glue.placements.map { rippedFrom[it.assembly] ?: it.assembly }.distinct(),
      fromPanels = glue.placements.map { rippedFromPanel[it.assembly] ?: it.assembly }.distinct(),
      turned = glue.placements.map { abs(it.transform.a) < HALF },
      faces = faces,
    )
  }
}

/** The rip fence is set from the first rip, as the pieces of these rips are all one width. */
internal fun ripSticks(g: GuideContext, rips: List<Rip>): Stage {
  val first = rips.first()
  val panels = rips.map { it.panel }
  val title = "Rip ${joinAnd(panels.map { "panel ${it.parent}" }.distinct())} into sticks"
  val steps =
    listOf(
      "Wait until the glue has cured fully, as the glue's label says, before ripping: a joint " +
        "that is still soft can open under the blade.",
      "Set the rip fence ${g.f(first.width)} from the blade, and raise the blade just over " +
        "${g.f(first.depth)}.",
    ) +
      rips.map {
        "Rip ${g.label(it.panel)} into ${plural(it.count, "stick")}, each " +
          "${g.f(it.width)} × ${g.f(it.depth)}."
      } +
      listOf(
        "The panels were glued with a kerf's width to spare between sticks, so every cut falls " +
          "there and no stick comes out short.",
        "Keep the sticks of ${g.labels(panels)} in the order they come off the saw" +
          "${if (panels.size > 1) ", each panel's apart from the others" else ""}, and mark " +
          "their top faces.",
      ) +
      listOfNotNull(
        first.into?.let {
          "This uses up ${g.labels(panels)}: ${if (rips.size > 1) "their" else "its"} sticks " +
            "are glued into panel $it next."
        },
      )
  val callouts =
    listOf(
      Callout(
        CalloutKind.WARNING,
        "Use the riving knife and a push stick, and never trap a stick between blade and fence " +
          "with your hand: a narrow piece kicks back hard.",
      ),
    )
  return stage(StageKind.RIP_ASSEMBLY, title, steps, callouts)
}

/**
 * Ripped pieces glued side by side into a panel that is not flattened afterwards: flattening a
 * glue-up of turned sticks would leave the turned ones short of square, so it is glued flat with
 * cauls and sanded flush instead.
 */
internal fun glueSticks(g: GuideContext, s: StickGlue): Stage {
  val panel = s.panel
  val label = g.label(panel)
  val order =
    if (s.from.size > 1) "the sticks of ${joinAnd(s.from)} in turn, each in the order it was ripped"
    else "in the order they were ripped"
  val steps =
    mutableListOf(
      "${label.replaceFirstChar { it.uppercase() }} is glued from the " +
        "${plural(s.turned.size, "stick")} of ${panelsOf(s.fromPanels)}.",
      "Lay the ${plural(s.turned.size, "stick")} side by side, $order.",
    )
  if (s.turned.any { it }) {
    steps +=
      "Turn every other stick (sticks 2, 4, 6, …) 90° about its length, so its strips run the " +
        "other way. This is the weave."
  }
  steps +=
    "Dry-fit the sticks in the order laid out, with the clamps and cauls set, before you spread " +
      "any glue."
  val size = "${g.f(panel.millHeight)} thick and ${g.f(panel.length)} long"
  val subs = s.subPanels
  if (subs.isEmpty()) {
    steps +=
      "Glue them into $label on a flat surface, with cauls clamped across the sticks so their " +
        "faces stay level. It is ${g.f(panel.width)} wide, $size."
  } else {
    var next = 1
    val which = subs.map { sub ->
      val range = next until next + sub.strips.size
      next = range.last + 1
      "${sub.name} from ${numbered("stick", range)}, ${g.f(sub.width)} wide"
    }
    steps +=
      "Glue $label as ${subs.size} sub-panels, each narrow enough for the crosscut: " +
        "${joinAnd(which)}."
    steps +=
      "Glue each on a flat surface, with cauls clamped across the sticks so their faces stay " +
        "level. Each is $size."
  }
  val them = if (subs.isEmpty()) label else "the sub-panels"
  steps +=
    "Once the glue has cured, sand both faces flush. Do not flatten $them with a planer or " +
      "sander: taking the faces down would leave the turned cells short of square."
  val tip =
    Callout(
      CalloutKind.TIP,
      "Lay packing tape or wax paper under the sticks and on the cauls, so squeeze-out does not " +
        "glue them to the bench.",
    )
  val title = "Glue up $label"
  return stage(StageKind.GLUE_PANELS, title, steps, listOf(tip), stickTurnDiagram(g, s))
}

/** `panel 1`, or `panels 1 and 2`, from the names of whole panels. */
internal fun panelsOf(names: List<String>): String =
  (if (names.size == 1) "panel " else "panels ") + joinAnd(names)
