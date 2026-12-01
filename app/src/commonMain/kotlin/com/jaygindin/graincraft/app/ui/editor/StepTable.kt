package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.guide.StageStep

/** Columns that hold only a short number or count, so they take their content's width. */
private val NUMBER_COLUMNS = setOf("Strip", "Row", "Column", "Panel", "Parts")

/** A guide table: a header row, then one row per entry, each cell shown exactly as given. */
@Composable
internal fun StepTable(table: StageStep.Table, modifier: Modifier) {
  Column(modifier.testTag("step-table")) {
    TableRow(table.columns, table.columns, MaterialTheme.typography.labelMedium, Modifier)
    HorizontalDivider()
    table.rows.forEachIndexed { i, row ->
      TableRow(
        row,
        table.columns,
        MaterialTheme.typography.bodySmall,
        Modifier.testTag("step-table-row-$i"),
      )
      if (i < table.rows.lastIndex) HorizontalDivider()
    }
  }
}

@Composable
private fun TableRow(
  cells: List<String>,
  columns: List<String>,
  style: TextStyle,
  modifier: Modifier,
) {
  // One semantics node per row, so a row reads as its cells in order.
  Row(
    modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = Spacing.xs),
  ) {
    cells.forEachIndexed { c, cell ->
      val width = if (columns[c] in NUMBER_COLUMNS) Modifier else Modifier.weight(1f)
      Text(cell, style = style, modifier = width.padding(end = Spacing.md))
    }
  }
}
