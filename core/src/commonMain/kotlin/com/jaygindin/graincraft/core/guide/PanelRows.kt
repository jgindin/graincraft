package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.recipe.Step

// A painted grid's rows each come from one of several panels: reading which rows each panel makes
// from the slice glue-up, and wording it.

/** The rows (numbered from 1) a painted panel's slices make, and those turned 180°. */
internal data class PanelRows(
  val panel: String,
  val subPanels: List<String>,
  val rows: List<Int>,
  val turned: List<Int>,
)

/** The glue-up's rows as indices into its placements: a row's slices share one transform. */
internal fun rowsOf(glue: Step.Glue): List<List<Int>> {
  val rows = mutableListOf<MutableList<Int>>()
  glue.placements.forEachIndexed { i, p ->
    if (i > 0 && p.transform == glue.placements[i - 1].transform) rows.last() += i
    else rows += mutableListOf(i)
  }
  return rows
}

/**
 * Each panel the rows come from, in order of first use, with its rows. A row is turned when its
 * transform is a half turn from that of the panel's first row.
 */
internal fun panelRows(glue: Step.Glue, cuts: List<Cut>, rows: List<List<Int>>): List<PanelRows> {
  val byPanel = rows.withIndex().groupBy { (_, row) -> cuts[row.first()].panel.parent }
  return byPanel.map { (panel, panelRows) ->
    val first = glue.placements[panelRows.first().value.first()].transform.inverse()
    PanelRows(
      panel = panel,
      subPanels = panelRows.first().value.map { cuts[it].panel.name }.sorted(),
      rows = panelRows.map { it.index + 1 },
      turned =
        panelRows
          .filter { (_, row) -> (glue.placements[row.first()].transform * first).a < 0 }
          .map { it.index + 1 },
    )
  }
}

/** Which rows each panel makes; a split panel's row is one slice of each of its sub-panels. */
internal fun paintedRowSteps(a: Arrangement): List<String> {
  val steps = mutableListOf<String>()
  val split = a.painted.firstOrNull { it.subPanels.size > 1 }
  if (split != null) {
    val turned =
      if (a.painted.any { it.turned.isNotEmpty() }) {
        " A turned row is turned as a whole, so its slices go in the other order."
      } else ""
    steps +=
      "Make each row from one slice of each of its panel's sub-panels, side by side in order: " +
        "${joinAnd(split.subPanels.map { it.removePrefix(split.panel) })}.$turned"
  }
  steps += "Take each row's slices from its panel, laying the rows in order from one end:"
  for (p in a.painted) {
    val turned =
      when (p.turned.size) {
        0 -> ""
        1 -> ", with row ${p.turned.single()} turned 180° end for end"
        else -> ", with rows ${joinAnd(p.turned.map { "$it" })} turned 180° end for end"
      }
    steps += "Panel ${p.panel}: rows ${p.rows.joinToString(", ")}$turned."
  }
  return steps
}
