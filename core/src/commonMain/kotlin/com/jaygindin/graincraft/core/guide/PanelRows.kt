package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.roundToLong

// Rows read from the slice glue-up, and worded: a painted grid's rows each come from one of several
// panels, and a chaotic board's rows are each turned and shifted as its seed draws them.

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
internal fun paintedRowSteps(a: Arrangement): List<StageStep> {
  val steps = mutableListOf<StageStep>()
  val split = a.painted.firstOrNull { it.subPanels.size > 1 }
  if (split != null) {
    val turned =
      if (a.painted.any { it.turned.isNotEmpty() }) {
        " A turned row is turned as a whole, so its slices go in the other order."
      } else ""
    steps +=
      StageStep.Text(
        "Make each row from one slice of each of its panel's sub-panels, side by side in " +
          "order: ${joinAnd(split.subPanels.map { it.removePrefix(split.panel) })}.$turned",
      )
  }
  val only = a.painted.singleOrNull()
  steps +=
    if (only != null) {
      // One panel makes every row, so there is no list to tabulate.
      val turned =
        when (only.turned.size) {
          0 -> ""
          1 -> ", with row ${only.turned.single()} turned 180° end for end"
          else -> ", with rows ${joinAnd(only.turned.map { "$it" })} turned 180° end for end"
        }
      StageStep.Text(
        "Take every row's slices from panel ${only.panel}: rows ${only.rows.joinToString(", ")}" +
          "$turned.",
      )
    } else {
      StageStep.Table(
        "Take each row's slices from its panel, laying the rows in order from one end:",
        listOf("Panel", "Rows", "Turned 180°"),
        a.painted.map { p ->
          listOf(
            p.panel,
            p.rows.joinToString(", "),
            p.turned.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "—",
          )
        },
      )
    }
  return steps
}

/** A row turned 180° or not, then moved `shift` across the block (positive to the right). */
internal data class RowDraw(val turned: Boolean, val shift: Length)

/**
 * Each row's turn and shift, read from the transform its slices share: a turned row maps the
 * panel's width the other way across, and is shifted from where the panel, `width` wide, would be
 * centred on a board `board` wide.
 */
internal fun rowDraws(glue: Step.Glue, width: Length, board: Length): List<RowDraw> {
  val centred = (board - width).nanometres / 2.0
  return rowsOf(glue).map { row ->
    val t = glue.placements[row.first()].transform
    val turned = t.b < 0
    val start = if (turned) t.ty - width.nanometres else t.ty
    RowDraw(turned, Length((start - centred).roundToLong()))
  }
}

/**
 * Every row of a chaotic board, as drawn. Right is the way panel 1's strips run when it is glued up
 * left to right, so an unturned row shifted right moves its first strip away from the left side.
 */
internal fun drawnRowSteps(g: GuideContext, a: Arrangement): List<StageStep> {
  fun shiftOf(draw: RowDraw): String =
    when {
      draw.shift > Length.ZERO -> "${g.f(draw.shift)} right"
      draw.shift < Length.ZERO -> "${g.f(Length.ZERO - draw.shift)} left"
      else -> "centred"
    }
  val lay =
    StageStep.Text(
      "Lay the rows in order from one end, each centred across the block and then shifted as " +
        "listed, left and right as panel 1 was glued up. A turned row is turned end for end as " +
        "a whole, so its slices go in the other order.",
    )
  val only = a.drawn.singleOrNull()
  // A single row is a sentence; two or more are a table.
  return if (only != null) {
    val turn = if (only.turned) "turned 180°" else "not turned"
    val shift = shiftOf(only).let { if (it == "centred") it else "shifted $it" }
    listOf(lay, StageStep.Text("Row 1: $turn, $shift."))
  } else {
    listOf(
      lay,
      StageStep.Table(
        "Each row's turn and shift:",
        listOf("Row", "Turned", "Shift"),
        a.drawn.mapIndexed { i, draw ->
          listOf("${i + 1}", if (draw.turned) "Yes, 180°" else "No", shiftOf(draw))
        },
      ),
    )
  }
}
