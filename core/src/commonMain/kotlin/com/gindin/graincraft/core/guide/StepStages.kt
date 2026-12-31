package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.design.FlatteningMethod
import com.gindin.graincraft.core.layout.Piece
import com.gindin.graincraft.core.recipe.ArrangeRule
import com.gindin.graincraft.core.shop.FlatteningTool
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.sum

// One stage template per kind of shop step. The templates read plain descriptions of the panels,
// cuts and glue-ups, so the same sentences serve every way of working out a build.

/**
 * A strip across a panel as the guide names it; the boards of a lamination are one strip. `heartUp`
 * is which way a face-grain board's heart side faces in the glue-up, and null for long grain on
 * edge.
 */
internal data class GuideStrip(
  val speciesId: String,
  val millWidth: Length,
  val heartUp: Boolean? = null,
)

/**
 * A long-grain glue-up, its strips milled to `millHeight` and `length`; `parent` is the panel it
 * was split from, or its own name. Its width is its strips' side by side, or `overallWidth` when
 * its pieces nest rather than stand side by side, as a tumbling cubes band's do.
 */
internal data class GuidePanel(
  val name: String,
  val mortar: Boolean,
  val strips: List<GuideStrip>,
  val millHeight: Length,
  val length: Length,
  val parent: String = name,
  val overallWidth: Length? = null,
) {
  val width: Length
    get() = overallWidth ?: strips.map { it.millWidth }.sum()
}

/** A panel flattened to `to` with `tool`. */
internal data class Flattened(val panel: GuidePanel, val to: Length, val tool: FlatteningTool)

/** `count` slices `thickness` thick, crosscut from a panel flattened to `depth`. */
internal data class Cut(
  val panel: GuidePanel,
  val count: Int,
  val thickness: Length,
  val kerf: Length,
  val depth: Length,
)

/**
 * Slices glued into a block `length × width`: each of `rows` rows takes one slice from each of
 * `panels`, with a row of `mortar` slices between rows when there is mortar. `shift` is how far
 * every other row moves across under a shifting rule. `pieces` lay the block out from above. A
 * `ragged` block has rows that start or end apart, so it is as wide as they reach together. Under
 * painted rows each row takes its slices from one of the panels instead, as `painted` lists. Under
 * random flips and shifts, `drawn` holds each row's turn and its shift from the centred position.
 */
internal class Arrangement(
  val rule: ArrangeRule,
  val panels: List<GuidePanel>,
  val mortar: List<GuidePanel>,
  val rows: Int,
  val shift: Length,
  val length: Length,
  val width: Length,
  val pieces: List<Piece>,
  val ragged: Boolean = false,
  val painted: List<PanelRows> = emptyList(),
  val drawn: List<RowDraw> = emptyList(),
)

/**
 * The glue-up a trim cuts to the finished size; `ends` is whether its ends are cut too. Ragged
 * ends, such as a chevron's slid columns, are cut `firstCut` from the tip of the first column's
 * first end, rather than evenly from each end. `sides` is what comes off each side.
 */
internal data class TrimCut(
  val ends: Boolean,
  val length: Length,
  val sides: SideTrim,
  val firstCut: Length? = null,
)

/**
 * What a trim takes off the sides, `left` and `right` as panel 1 was glued up. `ragged` sides, such
 * as a basketweave's shifted rows, are measured from their outermost tips. `angled` ones come from
 * an angle, as tumbling cubes' bands do, so they are shown to the 64th.
 */
internal data class SideTrim(
  val left: Length,
  val right: Length,
  val ragged: Boolean = false,
  val angled: Boolean = false,
) {
  companion object {
    /** The same from each side of a glue-up `width` wide, to leave `finished`. */
    fun even(width: Length, finished: Length): SideTrim =
      ((width - finished) / 2).let { SideTrim(it, it) }
  }
}

/** A board flattened before it is ripped, to `thickness`, rather than the finished board. */
internal data class FirstBoard(val label: String, val thickness: Length)

/**
 * `tool` is what a split panel is split for; it is read only when there is more than one.
 * `crosscut` is whether the panels are then crosscut, which limits their width too.
 */
internal fun gluePanels(
  g: GuideContext,
  panels: List<GuidePanel>,
  tool: FlatteningTool?,
  crosscut: Boolean,
): Stage {
  val parents = panels.filter { !it.mortar }.groupBy { it.parent }
  val mortar = panels.filter { it.mortar }
  val endGrain = !g.edgeGrain
  val title =
    when {
      !endGrain -> "Glue up the board"
      parents.size > 1 -> "Glue up the panels"
      mortar.isEmpty() -> "Glue up panel 1"
      else -> "Glue up panel 1 and the mortar panel"
    }
  val steps = mutableListOf<StageStep>()
  for ((parent, subPanels) in parents) {
    if (subPanels.size > 1) {
      val splitFor = g.tool(checkNotNull(tool) { "a panel is split for its flattening tool" })
      val what = if (endGrain) "Panel $parent" else "The board"
      val why =
        when {
          !endGrain -> "for the $splitFor; they are joined after flattening"
          crosscut -> "for the $splitFor and the crosscut"
          else -> "for the $splitFor"
        }
      steps +=
        StageStep.Text(
          "$what is made as ${subPanels.size} sub-panels " +
            "(${joinAnd(subPanels.map { it.name })}), each narrow enough $why.",
        )
    }
    steps += glueSteps(g, subPanels)
  }
  if (mortar.isNotEmpty()) steps += StageStep.Text(mortarStep(g, mortar))
  ringStep(panels)?.let { steps.add(0, StageStep.Text(it)) }
  dryFitStep(steps)?.let { steps.add(0, StageStep.Text(it)) }
  steps +=
    StageStep.Text(
      "Clamp with even pressure until glue beads along every joint, and let it cure as the " +
        "glue's label says.",
    )
  val tip =
    Callout(
      CalloutKind.TIP,
      "Alternate clamps above and below the panel, and use cauls, so it stays flat.",
    )
  return stage(StageKind.GLUE_PANELS, title, steps, listOf(tip), glueDiagram(g, panels))
}

/** `joined` is whether the flattened sub-panels are then glued into one board edge to edge. */
internal fun flattenPanels(g: GuideContext, flattened: List<Flattened>, joined: Boolean): Stage {
  val panel1 = flattened.filter { !it.panel.mortar }
  val mortar = flattened.filter { it.panel.mortar }
  val first = panel1.first()
  val tool = g.tool(first.tool)
  val t = g.design.finished.thickness
  // A build with generations says which panels it flattens, as the stages after it use them up.
  val names =
    if (g.generations) g.labels(panel1.map { it.panel }) else joinAnd(panel1.map { it.panel.name })
  // Long-grain boards print to the 64th: a split one is left 1/32" proud, which 1/16" precision
  // would round back up to the thickness it was milled to.
  val steps =
    if (g.edgeGrain) {
      if (panel1.size == 1) {
        listOf(
          "Flatten both faces of the board with the $tool, " +
            "from ${g.fine(first.panel.millHeight)} to ${g.fine(t)}.",
        )
      } else {
        listOf("Flatten $names with the $tool to ${g.fine(first.to)}.") +
          if (joined) {
            listOf(
              "Glue the sub-panels together edge to edge, in order.",
              "Level the joint to ${g.fine(t)} with a hand plane or sander.",
            )
          } else emptyList()
      }
    } else {
      listOfNotNull(
        "Flatten $names with the $tool, from ${g.fine(first.panel.millHeight)} to " +
          "${g.fine(first.to)}, the row height.",
        mortar.firstOrNull()?.let { m ->
          "Flatten ${joinAnd(mortar.map { it.panel.name })} with the ${g.tool(m.tool)}, " +
            "from ${g.fine(m.panel.millHeight)} to ${g.fine(m.to)}, the mortar width."
        },
      )
    }
  // The title names the panel the flattened ones were split from, as the next stage cuts it.
  val title =
    when {
      g.edgeGrain -> "Flatten the board"
      g.generations -> "Flatten ${joinAnd(panel1.map { "panel ${it.panel.parent}" }.distinct())}"
      else -> "Flatten the panels"
    }
  val tip =
    Callout(
      CalloutKind.TIP,
      "Scrape off dried glue first, take light passes and turn the panel over between passes, " +
        "so both faces end flat and parallel.",
    )
  return stage(StageKind.FLATTEN_PANELS, title, steps, listOf(tip))
}

internal fun crosscut(g: GuideContext, cuts: List<Cut>): Stage {
  val t = cuts.first().thickness
  val panels = cuts.map { it.panel }.distinct()
  // The title names the panel the sub-panels were split from, as the next stage uses its slices.
  val title =
    if (g.generations) {
      "Crosscut ${joinAnd(panels.map { "panel ${it.parent}" }.distinct())} into slices"
    } else "Crosscut the slices"
  val squared = if (g.generations) g.labels(panels) else "each panel"
  val steps =
    listOf(
      "Square one end of $squared first, taking off as little as you can.",
      "Set a stop block ${g.f(t)} from the blade, so every slice is the same thickness.",
    ) +
      cuts.map { "Cut ${plural(it.count, "slice")} ${g.f(t)} thick from ${g.label(it.panel)}." } +
      when {
        !g.generations -> "Keep each panel's slices stacked in cutting order."
        panels.size > 1 ->
          "Keep the slices of $squared stacked in cutting order, each panel's in its own stack."
        else -> "Keep the slices of $squared stacked in cutting order."
      }
  val callouts =
    listOf(
      Callout(
        CalloutKind.WARNING,
        "Cut on a crosscut sled or miter saw with the stop block before the blade. Never use " +
          "the rip fence as a stop: a slice trapped between fence and blade kicks back.",
      ),
      Callout(
        CalloutKind.TIP,
        "Mark the top face of the panel before cutting, so no slice gets turned by mistake.",
      ),
    )
  val diagram = crosscutDiagram(g, cuts.first { !it.panel.mortar })
  return stage(StageKind.CROSSCUT, title, steps, callouts, diagram)
}

internal fun arrangeAndGlue(g: GuideContext, a: Arrangement): Stage {
  val steps =
    mutableListOf<StageStep>(
      StageStep.Text("Turn every slice a quarter turn so its end grain faces up."),
    )
  if (a.panels.size > 1 && a.rule != ArrangeRule.PAINTED_ROWS) {
    steps +=
      StageStep.Text(
        "Make each row from one slice of each sub-panel, side by side in order: " +
          "${joinAnd(a.panels.map { it.name })}.",
      )
  }
  steps += arrangeSteps(g, a)
  // Shifted bands are as wide as the angle makes them.
  val width = if (a.rule == ArrangeRule.BANDS_SHIFTED_HALF) g.fp(a.width) else g.f(a.width)
  val across =
    if (a.ragged && a.rule != ArrangeRule.BANDS_SHIFTED_HALF) {
      ", measured across the outermost tips"
    } else ""
  steps +=
    StageStep.Text(
      "Glue the rows into a block ${g.f(a.length)} long and $width wide$across; the sides are " +
        "trimmed later.",
    )
  val callouts =
    listOf(
      Callout(
        CalloutKind.TIP,
        "Dry-fit and number the rows first. End grain soaks up glue, so spread it on both faces, " +
          "and glue a few rows at a time if your glue's open time is short.",
      ),
      Callout(
        CalloutKind.TIP,
        "Clamp along the rows and lightly across them, checking that the block stays flat.",
      ),
    )
  return stage(
    StageKind.ARRANGE_AND_GLUE,
    "Arrange and glue the slices",
    steps,
    callouts,
    arrangeDiagram(g, a),
  )
}

/**
 * How the rows go together under the arrangement's rule. A single row has no other row to turn or
 * shift, so it is laid the same way round whatever the rule. Rules that never arrange slices, and
 * those of patterns not built yet, have no wording.
 */
private fun arrangeSteps(g: GuideContext, a: Arrangement): List<StageStep> {
  val sameWay = listOf(StageStep.Text("Lay every row the same way round."))
  return when (a.rule) {
    ArrangeRule.SAME_WAY -> sameWay
    ArrangeRule.ALTERNATE_ROTATED ->
      if (a.rows > 1) listOf(StageStep.Text(rotatedRows(a))) else sameWay
    ArrangeRule.ALTERNATE_SHIFTED_WITH_MORTAR ->
      if (a.rows > 1) shiftedRowsWithMortar(g, a).map { StageStep.Text(it) } else sameWay
    ArrangeRule.ROWS_SHIFTED_BY_CELL ->
      if (a.rows > 1) {
        listOf(
          StageStep.Text(
            "Shift every other row (rows 2, 4, 6, …) ${g.f(a.shift)} across the width, one " +
              "cell, so every cell lies beside cells woven the other way.",
          ),
        )
      } else sameWay
    ArrangeRule.PAINTED_ROWS -> paintedRowSteps(a)
    ArrangeRule.RANDOM_FLIPS_AND_SHIFTS -> drawnRowSteps(g, a)
    ArrangeRule.BANDS_SHIFTED_HALF ->
      if (a.rows > 1) {
        listOf(
          StageStep.Text(
            "Shift every other row (rows 2, 4, 6, …) ${g.fp(a.shift)} across the width, half " +
              "a period, so each row's down triangles meet the next row's up triangles in " +
              "the cubes' top faces.",
          ),
        )
      } else sameWay
    ArrangeRule.PANEL,
    ArrangeRule.BOOK_OPENED,
    ArrangeRule.STICKS_ALTERNATE_TURNED,
    ArrangeRule.STAIRCASE,
    ArrangeRule.COLUMNS_MIRRORED_AND_SLID -> emptyList()
  }
}

private fun rotatedRows(a: Arrangement): String {
  val reversed =
    if (a.panels.size > 1) {
      ", taking its slices in reverse order (${joinAnd(a.panels.reversed().map { it.name })})"
    } else ""
  return "Rotate every other row 180° (rows 2, 4, 6, …): turn the whole row end for end$reversed. " +
    "This moves the colours over by one square."
}

private fun shiftedRowsWithMortar(g: GuideContext, a: Arrangement): List<String> {
  val mortar =
    if (a.mortar.size > 1) "one slice from each of ${joinAnd(a.mortar.map { it.name })}"
    else "one slice of the mortar panel"
  return listOf(
    "Shift every other brick row (brick rows 2, 4, 6, …) ${g.f(a.shift)} across the width, " +
      "so the joints between bricks stagger.",
    "Glue a mortar row between each pair of brick rows: $mortar, side by side. That makes " +
      "${plural(a.rows, "brick row")} and ${plural(a.rows - 1, "mortar row")}.",
  )
}

/**
 * The finished board's flattening, or with [first] that of a board flattened on both faces before
 * it is ripped, [allowance] coming off each face.
 */
internal fun flattenBoard(
  g: GuideContext,
  method: FlatteningMethod,
  allowance: Length,
  first: FirstBoard? = null,
): Stage {
  val how =
    when (method) {
      FlatteningMethod.DRUM_SANDER -> "drum sander, taking very light passes"
      FlatteningMethod.ROUTER_SLED -> "router sled, then sand out the router marks"
      FlatteningMethod.BELT_AND_ORBITAL ->
        "belt sander, checking often with a straightedge, then a random-orbit sander"
    }
  val steps =
    listOf(
      if (first == null) {
        "Flatten both faces to ${g.f(g.design.finished.thickness)} with the $how. That removes " +
          "about ${g.f(allowance)} in all."
      } else {
        "Flatten both faces of ${first.label} to ${g.f(first.thickness)} with the $how, taking " +
          "about ${g.f(allowance)} off each face."
      },
    )
  val callouts =
    listOfNotNull(
      Callout(
        CalloutKind.WARNING,
        "Never put an end-grain board through a thickness planer, however wide: the knives " +
          "catch the end grain and can break the board apart and throw the pieces.",
      ),
      if (method == FlatteningMethod.ROUTER_SLED) {
        Callout(
          CalloutKind.TIP,
          "Clamp sacrificial strips along the edges, or chamfer them first, so the bit doesn't " +
            "chip out the end grain where it leaves the board.",
        )
      } else null,
    )
  val title = if (first == null) "Flatten the board" else "Flatten the staircase"
  return stage(StageKind.FLATTEN_BOARD, title, steps, callouts)
}

private fun sideTrim(g: GuideContext, sides: SideTrim): String {
  fun f(length: Length) = if (sides.angled) g.fp(length) else g.f(length)
  val left = f(sides.left)
  val right = f(sides.right)
  return when {
    !sides.ragged -> "$left from each side"
    left == right -> "$left from each side, measured from the outermost tips"
    else ->
      "$left from the left side and $right from the right, each measured from that side's " +
        "outermost tip, left and right as panel 1 was glued up"
  }
}

internal fun trim(g: GuideContext, cut: TrimCut): Stage {
  val finished = g.design.finished
  val side =
    "Trim both sides to make the board ${g.f(finished.width)} wide, taking ${sideTrim(g, cut.sides)}."
  val steps =
    if (cut.firstCut != null) {
      listOf(
        "Cut both ends square to make the board ${g.f(finished.length)} long: the first cut " +
          "${g.fp(cut.firstCut)} from the tip of column 1, and the second " +
          "${g.f(finished.length)} beyond it. Both cuts go through every column, so no ragged " +
          "end is left.",
        side,
      )
    } else if (cut.ends) {
      listOf(
        "Trim both ends to make the board ${g.f(finished.length)} long, taking " +
          "${g.f((cut.length - finished.length) / 2)} from each end.",
        side,
      )
    } else {
      listOf(
        side,
        "Leave the ends: they are the long-grain faces of the outer rows, already flat and square.",
      )
    }
  val tip =
    Callout(
      CalloutKind.TIP,
      "Back each cut with a scrap so the wood doesn't chip out where the blade leaves it.",
    )
  return stage(StageKind.TRIM, "Trim to size", steps, listOf(tip))
}
