package com.gindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.lumber.BoardLumberState
import com.gindin.graincraft.app.ui.lumber.FromYourLumber
import com.gindin.graincraft.app.ui.lumber.notPlannedText
import com.gindin.graincraft.app.ui.preview.ColorSwatch
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.fabrication.StockLumber
import com.gindin.graincraft.core.fabrication.cutListTable
import com.gindin.graincraft.core.fabrication.formatBoardFeet
import com.gindin.graincraft.core.stock.ToBuy
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods

private val SWATCH = 16.dp
private val COUNT_COLUMN = 32.dp
private val PANELS_COLUMN = 48.dp
private const val WOOD_WEIGHT = 1f
private const val SIZE_WEIGHT = 1.4f
private const val MILL_WEIGHT = 1.4f

/**
 * What comes from the owner's lumber, what to buy of each wood in each thickness, milling waste
 * included, and the cut list of every milled part. With no lumber to plan from, everything is to
 * buy.
 *
 * @param lumber the board's plan; one for another compile than [compiled], such as while an edit is
 *   being planned, is not used.
 * @param open the ids of the pieces whose cuts are shown. The caller keeps it, because this tab
 *   comes and goes with the other tabs and with a design that can't be built.
 */
@Composable
internal fun LumberTab(
  compiled: CompiledDesign,
  woods: Woods,
  lumber: BoardLumberState?,
  open: MutableState<Set<String>>,
  modifier: Modifier,
) {
  val planned = lumber?.takeIf { it.compiled === compiled && it.pieces.isNotEmpty() }
  ScrollingColumn(
    "lumber-scrollbar",
    modifier,
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    contentPadding = PaddingValues(Spacing.lg),
  ) {
    val fromRack = planned != null && planned.plan.pieces.isNotEmpty()
    if (fromRack) {
      FromYourLumber(planned, woods, open.value) { id ->
        open.value = if (id in open.value) open.value - id else open.value + id
      }
    }
    Text(
      "Shopping list",
      style = MaterialTheme.typography.titleSmall,
      modifier = if (fromRack) Modifier.padding(top = Spacing.md) else Modifier,
    )
    if (planned == null) {
      ToBuyList(compiled.lumber.byStock.map { BuyLine(it, null) }, compiled.lumber.total, woods)
    } else {
      PlannedShopping(planned, woods)
    }
    Text(
      "Cut list",
      style = MaterialTheme.typography.titleSmall,
      modifier = Modifier.padding(top = Spacing.md),
    )
    CutListTable(compiled.cutList, woods)
  }
}

/**
 * What the owner's lumber leaves to buy, and why any of it is to buy although they have its wood.
 */
@Composable
private fun PlannedShopping(planned: BoardLumberState, woods: Woods) {
  val f = LocalUnitFormatter.current
  val shopping = planned.shopping
  if (shopping.lines.isEmpty()) {
    Text(
      "Nothing to buy.",
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.testTag("lumber-nothing"),
    )
    return
  }
  notPlannedText(planned, woods)?.let {
    Text(
      it,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.testTag("lumber-not-planned"),
    )
  }
  ToBuyList(shopping.lines.map { BuyLine(it.lumber, it.boardText(f)) }, shopping.total, woods)
}

/** A line of the shopping list; [board] is the smallest board that will do, when it is known. */
private class BuyLine(val lumber: StockLumber, val board: String?)

/**
 * The smallest board to look for. A size to buy at least is given to the 64th, because one rounded
 * down to the owner's precision could be too small.
 */
private fun ToBuy.boardText(f: UnitFormatter): String {
  val length = f.formatFine(minLength)
  return minWidth?.let { "Boards at least ${f.formatFine(it)} wide and $length long" }
    ?: "Glue up from narrower boards, at least $length long"
}

@Composable
private fun ToBuyList(lines: List<BuyLine>, total: Double, woods: Woods) {
  lines.forEach { ToBuyRow(it, woods) }
  HorizontalDivider()
  Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag("lumber-total"),
  ) {
    Text("Total", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
    Text(formatBoardFeet(total), style = MaterialTheme.typography.titleSmall)
  }
  Text(
    "Board feet include extra for defects and milling, as set in Shop.",
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun ToBuyRow(line: BuyLine, woods: Woods) {
  val lumber = line.lumber
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    modifier =
      Modifier.fillMaxWidth()
        .semantics(mergeDescendants = true) {}
        .testTag("lumber-${lumber.speciesId}-${lumber.stock?.quarters ?: "thicker"}"),
  ) {
    ColorSwatch(woods.byId(lumber.speciesId)?.raw?.base, size = SWATCH)
    Column(Modifier.weight(1f)) {
      Text(
        "${woods.nameOf(lumber.speciesId)}, ${lumber.stockLabel}",
        style = MaterialTheme.typography.bodyMedium,
      )
      line.board?.let {
        Text(
          it,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Text(formatBoardFeet(lumber.boardFeet), style = MaterialTheme.typography.bodyMedium)
  }
}

/** The shared cut-list rows, the same ones the shop packet prints. */
@Composable
private fun CutListTable(parts: List<CutPart>, woods: Woods) {
  val table = cutListTable(parts, woods, LocalUnitFormatter.current)
  Column {
    CutRow(MaterialTheme.typography.labelMedium, table.headers, Modifier.testTag("cut-header"))
    HorizontalDivider()
    table.rows.forEachIndexed { i, row ->
      CutRow(MaterialTheme.typography.bodySmall, row.cells, Modifier.testTag("cut-$i"))
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    Text(
      table.legend,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(top = Spacing.sm),
    )
  }
}

/** Wood, quantity, size, what to mill it from and its panels, in that order. */
@Composable
private fun CutRow(style: TextStyle, cells: List<String>, modifier: Modifier) {
  Row(
    modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = Spacing.xs),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
  ) {
    Cell(cells[0], style, Modifier.weight(WOOD_WEIGHT))
    Cell(cells[1], style, Modifier.width(COUNT_COLUMN), TextAlign.End)
    Cell(cells[2], style, Modifier.weight(SIZE_WEIGHT))
    Cell(cells[3], style, Modifier.weight(MILL_WEIGHT))
    Cell(cells[4], style, Modifier.width(PANELS_COLUMN))
  }
}

@Composable
private fun Cell(
  text: String,
  style: TextStyle,
  modifier: Modifier,
  align: TextAlign = TextAlign.Start,
) {
  Text(text, style = style, textAlign = align, modifier = modifier)
}

internal fun Woods.nameOf(id: String): String = byId(id)?.name ?: id
