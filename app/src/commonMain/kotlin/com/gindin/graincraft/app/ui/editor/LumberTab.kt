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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.lumber.BoardLumber
import com.gindin.graincraft.app.ui.lumber.BoardLumberState
import com.gindin.graincraft.app.ui.lumber.CheckingLumber
import com.gindin.graincraft.app.ui.lumber.CheckingRow
import com.gindin.graincraft.app.ui.lumber.FromYourLumber
import com.gindin.graincraft.app.ui.lumber.FromYourLumberHeading
import com.gindin.graincraft.app.ui.lumber.InUseNotes
import com.gindin.graincraft.app.ui.lumber.LumberOfBoard
import com.gindin.graincraft.app.ui.lumber.OpenPieces
import com.gindin.graincraft.app.ui.lumber.ProgressNotes
import com.gindin.graincraft.app.ui.lumber.ShoppingHeading
import com.gindin.graincraft.app.ui.lumber.ShoppingList
import com.gindin.graincraft.app.ui.lumber.beside
import com.gindin.graincraft.app.ui.lumber.notPlannedText
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.fabrication.cutListTable
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.fromPieces
import com.gindin.graincraft.core.wood.Woods

private val COUNT_COLUMN = 32.dp
private val PANELS_COLUMN = 48.dp
private const val WOOD_WEIGHT = 1f
private const val SIZE_WEIGHT = 1.4f
private const val MILL_WEIGHT = 1.4f

/**
 * What comes from the owner's lumber, what to buy of each wood in each thickness, milling waste
 * included, and the cut list of every milled part. With no lumber to plan from, everything is to
 * buy. While the board is being planned only the cut list shows, and what is being checked.
 *
 * @param lumber the board's plan, or that it is being planned. One for another compile than
 *   [compiled] is not used.
 * @param open the pieces whose cuts are shown. The caller keeps it, because this tab comes and goes
 *   with the other tabs and with a design that can't be built.
 * @param board what the owner can do with the board, or null where it is only to look at.
 */
@Composable
internal fun LumberTab(
  compiled: CompiledDesign,
  woods: Woods,
  lumber: LumberOfBoard?,
  open: OpenPieces,
  board: BoardLumber?,
  modifier: Modifier,
) {
  val known = lumber.beside(compiled)
  val planned = known as? BoardLumberState
  ScrollingColumn(
    "lumber-scrollbar",
    modifier,
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    contentPadding = PaddingValues(Spacing.lg),
  ) {
    // Without any lumber a board can be started too: what it needs is then all to buy.
    val actions = board?.takeIf { lumber != null }
    FromYourLumberHeading(known?.isFromRack() == true, lumber?.build, compiled, actions)
    if (known is CheckingLumber) CheckingRow(known.trying)
    else FromRackAndToBuy(compiled, planned, woods, open, actions)
    Text(
      "Cut list",
      style = MaterialTheme.typography.titleSmall,
      modifier = Modifier.padding(top = Spacing.md),
    )
    CutListTable(compiled.cutList, known?.sources, woods)
  }
}

/** A board in progress can hold nothing, when all its lumber is to buy. */
private fun LumberOfBoard.isFromRack(): Boolean =
  (this as? BoardLumberState)?.plan?.pieces?.isNotEmpty()
    ?: build?.let { it.cuts.isNotEmpty() || it.pieces.values.any { p -> p.isClaim } }
    ?: false

/**
 * What comes from the owner's pieces, if any does, and what is to buy. What a plan for an earlier
 * version of the board leaves to buy is not what it needs now, so then that waits for a new plan.
 */
@Composable
private fun FromRackAndToBuy(
  compiled: CompiledDesign,
  planned: BoardLumberState?,
  woods: Woods,
  open: OpenPieces,
  actions: BoardLumber?,
) {
  if (planned != null) {
    ProgressNotes(planned, actions)
    FromYourLumber(planned, woods, open, actions)
    InUseNotes(planned)
  }
  if (planned?.stale == true) return
  // What is found may leave nothing to buy, so until then there is no telling what is.
  planned?.looking?.let {
    CheckingRow(it.trying)
    return
  }
  ShoppingHeading(
    if (planned?.plan?.pieces.isNullOrEmpty()) Modifier else Modifier.padding(top = Spacing.md),
  )
  if (planned == null) ShoppingList(compiled.lumber, woods)
  else ShoppingList(planned.shopping, woods, notPlannedText(planned, woods))
}

/** The shared cut-list rows, the same ones the shop packet prints. */
@Composable
private fun CutListTable(parts: List<CutPart>, plan: LumberPlan?, woods: Woods) {
  val fromPieces = plan?.fromPieces(parts).orEmpty()
  val table = cutListTable(parts, woods, LocalUnitFormatter.current, fromPieces)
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
