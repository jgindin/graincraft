package com.gindin.graincraft.app.ui.lumber

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.editor.nameOf
import com.gindin.graincraft.app.ui.preview.ColorSwatch
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.fabrication.Lumber
import com.gindin.graincraft.core.fabrication.StockLumber
import com.gindin.graincraft.core.fabrication.formatBoardFeet
import com.gindin.graincraft.core.stock.Shopping
import com.gindin.graincraft.core.stock.boardText
import com.gindin.graincraft.core.wood.Woods

private val SWATCH = 16.dp

/** The Lumber tab's lines; the Start dialog over it has tags of its own. */
private const val TAB_TAGS = "lumber"

@Composable
internal fun ShoppingHeading(modifier: Modifier = Modifier) {
  Text("Shopping list", style = MaterialTheme.typography.titleSmall, modifier = modifier)
}

/** All the lumber a design takes, when none of it is the owner's. */
@Composable
internal fun ShoppingList(lumber: Lumber, woods: Woods) {
  ToBuyList(lumber.byStock.map { BuyLine(it, null) }, lumber.total, woods, TAB_TAGS)
}

/**
 * What the owner's lumber leaves to buy.
 *
 * @param notPlanned why any of it is to buy although they have its wood.
 * @param tags begins the test tag of each line.
 */
@Composable
internal fun ShoppingList(
  shopping: Shopping,
  woods: Woods,
  notPlanned: String? = null,
  tags: String = TAB_TAGS,
) {
  val f = LocalUnitFormatter.current
  if (shopping.lines.isEmpty()) {
    Text(
      "Nothing to buy.",
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.testTag("$tags-nothing"),
    )
    return
  }
  notPlanned?.let {
    Text(
      it,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.testTag("$tags-not-planned"),
    )
  }
  val lines = shopping.lines.map { BuyLine(it.lumber, it.boardText(f)) }
  ToBuyList(lines, shopping.total, woods, tags)
}

/** A line of the shopping list; [board] is the smallest board that will do, when it is known. */
private class BuyLine(val lumber: StockLumber, val board: String?)

@Composable
private fun ToBuyList(lines: List<BuyLine>, total: Double, woods: Woods, tags: String) {
  lines.forEach { ToBuyRow(it, woods, tags) }
  HorizontalDivider()
  Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag("$tags-total"),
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
private fun ToBuyRow(line: BuyLine, woods: Woods, tags: String) {
  val lumber = line.lumber
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    modifier =
      Modifier.fillMaxWidth()
        .semantics(mergeDescendants = true) {}
        .testTag("$tags-${lumber.speciesId}-${lumber.stock?.quarters ?: "thicker"}"),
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
