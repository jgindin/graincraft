package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.guide.StageStep

/** Columns that hold only a short number or count, so they take their content's width. */
private val NUMBER_COLUMNS = setOf("Strip", "Row", "Column", "Panel", "Parts")

/**
 * A guide table: a header row, then one row per entry, each cell shown exactly as given. Every
 * column has one width for the header and all the rows, so each column's cells start at one edge
 * down the table (see [ColumnFit]).
 */
@Composable
internal fun StepTable(table: StageStep.Table, modifier: Modifier) {
  val header = MaterialTheme.typography.labelMedium
  val body = MaterialTheme.typography.bodySmall
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val fits =
    remember(table, header, body, density) { columnFits(table, measurer, header, body, density) }
  BoxWithConstraints(modifier.testTag("step-table")) {
    val widths = with(density) { widths(fits, constraints.maxWidth).map { it.toDp() } }
    Column {
      TableRow(table.columns, widths, header, Modifier, "header")
      HorizontalDivider()
      table.rows.forEachIndexed { i, row ->
        TableRow(row, widths, body, Modifier.testTag("step-table-row-$i"), "cell-$i")
        if (i < table.rows.lastIndex) HorizontalDivider()
      }
    }
  }
}

/**
 * How wide a column wants to be, in px with the gap after it: [least] keeps its longest word whole
 * and [most] keeps every cell on one line. A number column always takes its widest cell.
 */
private class ColumnFit(val least: Int, val most: Int, val number: Boolean)

private fun columnFits(
  table: StageStep.Table,
  measurer: TextMeasurer,
  header: TextStyle,
  body: TextStyle,
  density: Density,
): List<ColumnFit> {
  val gap = with(density) { Spacing.md.roundToPx() }
  fun px(text: String, style: TextStyle) =
    measurer.measure(text, style, density = density).size.width
  return table.columns.mapIndexed { c, name ->
    val cells = listOf(name to header) + table.rows.map { it[c] to body }
    val most = cells.maxOf { (text, style) -> px(text, style) } + gap
    val number = name in NUMBER_COLUMNS
    val least =
      if (number) most
      else cells.maxOf { (text, style) -> text.split(' ').maxOf { px(it, style) } } + gap
    ColumnFit(least, most, number)
  }
}

/**
 * Each column's width in [room] px: every column gets its least width, and the rest goes to the
 * text columns as far as they want more, then equally. A table too narrow for its words shrinks
 * every column alike.
 */
private fun widths(fits: List<ColumnFit>, room: Int): List<Int> {
  val least = fits.sumOf { it.least }
  if (least >= room) return fits.map { it.least * room / least }
  val spare = room - least
  val wants = fits.sumOf { if (it.number) 0 else it.most - it.least }
  val texts = fits.count { !it.number }
  return fits.map { f ->
    when {
      f.number -> f.least
      wants <= spare -> f.most + (spare - wants) / texts
      else -> f.least + (f.most - f.least) * spare / wants
    }
  }
}

@Composable
private fun TableRow(
  cells: List<String>,
  widths: List<Dp>,
  style: TextStyle,
  modifier: Modifier,
  tag: String,
) {
  // One semantics node per row, so a row reads as its cells in order.
  Row(
    modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = Spacing.xs),
  ) {
    cells.forEachIndexed { c, cell ->
      Text(
        cell,
        style = style,
        modifier =
          Modifier.width(widths[c]).testTag("step-table-$tag-$c").padding(end = Spacing.md),
      )
    }
  }
}
