package com.gindin.graincraft.core.guide

// The steps of a strip glue-up: its strips, its dry-fit and its mortar boards.

/**
 * The strip order is the tables', so the dry-fit points at them, worded for what the stage has: one
 * table, a table for every panel, or tables beside panels of one strip. A stage with no table has
 * no order.
 */
internal fun dryFitStep(steps: List<StageStep>): String? {
  val tables = steps.count { it is StageStep.Table }
  // A panel of one strip is glued in a sentence of its own.
  val glued = steps.count {
    it is StageStep.Table || (it is StageStep.Text && it.text.startsWith("Glue up "))
  }
  val order =
    when {
      tables == 0 -> return null
      tables == 1 -> "the strips in the order of the table"
      tables == glued -> "each panel's strips in the order of its table"
      else -> "the strips in the order of the tables"
    }
  return "Dry-fit $order, with the clamps set, before you spread any glue."
}

/** The most boards whose heart sides the ring step names one by one. */
private const val NAMED_SIDES = 3

/**
 * How a face-grain glue-up's boards are laid: which way each heart side faces, from the left. Null
 * for any other glue-up, and for a single board, which has nothing to alternate with.
 */
internal fun ringStep(panels: List<GuidePanel>): String? {
  val boards = panels.flatMap { it.strips }.mapNotNull { it.heartUp }
  if (boards.size < 2) return null
  val named = boards.take(NAMED_SIDES).joinToString(", ") { if (it) "up" else "down" }
  val sides = if (boards.size > NAMED_SIDES) "$named and so on" else named
  return "Lay the boards side by side with the rings on their end grain alternating: heart side " +
    "(the face that was toward the tree's pith) $sides from the left, as the arcs in the diagram " +
    "show, so their cupping tends to cancel."
}

/**
 * One step per sub-panel of one panel, its strips numbered across the whole panel: a table of the
 * strips, or a sentence when the sub-panel is one strip.
 */
internal fun glueSteps(g: GuideContext, subPanels: List<GuidePanel>): List<StageStep> {
  var next = 1
  return subPanels.map { panel ->
    val range = next until next + panel.strips.size
    next = range.last + 1
    val which = if (subPanels.size > 1) " from ${numbered("strip", range)}" else ""
    val size =
      "It is ${g.fine(panel.width)} wide, with strips ${g.fine(panel.millHeight)} tall and " +
        "${g.f(panel.length)} long."
    if (panel.strips.size == 1) {
      val strip = panel.strips.single()
      StageStep.Text(
        "Glue up ${g.label(panel)}$which: ${g.name(strip.speciesId)} ${g.fine(strip.millWidth)}. $size",
      )
    } else {
      StageStep.Table(
        "Glue up ${g.label(panel)}$which, left to right. $size",
        listOf("Strip", "Wood", "Width"),
        panel.strips.mapIndexed { i, strip ->
          listOf("${range.first + i}", g.name(strip.speciesId), g.fine(strip.millWidth))
        },
      )
    }
  }
}

internal fun mortarStep(g: GuideContext, mortar: List<GuidePanel>): String {
  val m = mortar.first()
  val wood = g.name(m.strips.first().speciesId)
  val each = if (mortar.size > 1) "each " else ""
  val which =
    if (mortar.size > 1) "Mill ${joinAnd(mortar.map { it.name })} for the mortar rows"
    else "Mill the mortar panel"
  return "$which: ${each}one $wood board ${g.fine(m.width)} wide, ${g.fine(m.millHeight)} thick and " +
    "${g.f(m.length)} long. If you have no board that wide, glue ${each}one up from $wood " +
    "strips first."
}
