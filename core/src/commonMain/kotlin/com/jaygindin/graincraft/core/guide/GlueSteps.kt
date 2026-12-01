package com.jaygindin.graincraft.core.guide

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
      "It is ${g.f(panel.width)} wide, with strips ${g.f(panel.millHeight)} tall and " +
        "${g.f(panel.length)} long."
    if (panel.strips.size == 1) {
      val strip = panel.strips.single()
      StageStep.Text(
        "Glue up ${g.label(panel)}$which: ${g.name(strip.speciesId)} ${g.f(strip.millWidth)}. $size",
      )
    } else {
      StageStep.Table(
        "Glue up ${g.label(panel)}$which, left to right. $size",
        listOf("Strip", "Wood", "Width"),
        panel.strips.mapIndexed { i, strip ->
          listOf("${range.first + i}", g.name(strip.speciesId), g.f(strip.millWidth))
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
  return "$which: ${each}one $wood board ${g.f(m.width)} wide, ${g.f(m.millHeight)} thick and " +
    "${g.f(m.length)} long. If you have no board that wide, glue ${each}one up from $wood " +
    "strips first."
}
