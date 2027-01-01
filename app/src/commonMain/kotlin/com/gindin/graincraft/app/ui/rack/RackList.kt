package com.gindin.graincraft.app.ui.rack

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.isNarrow
import com.gindin.graincraft.app.ui.library.formatDate
import com.gindin.graincraft.app.ui.preview.ColorSwatch
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.app.ui.woods.FlagIcon
import com.gindin.graincraft.core.fabrication.formatBoardFeet
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.RackTotals
import com.gindin.graincraft.core.stock.Verdict
import com.gindin.graincraft.core.stock.WoodTotal
import com.gindin.graincraft.core.stock.boardFeet
import com.gindin.graincraft.core.stock.text
import com.gindin.graincraft.core.stock.valueOf
import com.gindin.graincraft.core.units.UnitFormatter
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_expand_less
import graincraft.app.generated.resources.ic_expand_more
import graincraft.app.generated.resources.ic_warning
import org.jetbrains.compose.resources.painterResource

// The floating Add button and the gap beside it.
private val FLOATING_BUTTON_ROOM = 72.dp

/** Each device took its leftovers off the same board, so the list can have too many. */
internal const val CHECK_LEFTOVERS = "Cut on two devices. Check its leftovers."

internal fun inUseText(use: PieceUse) = "In use for ${use.name}"

@Composable
internal fun PieceRow(
  row: RackRow,
  onRelabelDone: () -> Unit,
  onLeftoversChecked: () -> Unit,
  onClick: () -> Unit,
) {
  val f = LocalUnitFormatter.current
  val piece = row.piece
  val removed = piece.removed
  val dim = MaterialTheme.colorScheme.outline
  Card(
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    // A piece sits under its wood's row, indented so the two read as one group.
    modifier = Modifier.fillMaxWidth().padding(start = Spacing.xl),
  ) {
    ListItem(
      headlineContent = { Text(piece.label.toString()) },
      supportingContent = {
        Column {
          Text(rowDetails(row, f))
          row.usedBy?.let { Text(inUseText(it)) }
          if (piece.toRelabel) Text("Relabel this board: ${piece.relabelText()}")
          if (piece.checkLeftovers) Text(CHECK_LEFTOVERS)
        }
      },
      trailingContent = { RowTrailing(row, onRelabelDone, onLeftoversChecked) },
      colors =
        if (removed == null) ListItemDefaults.colors(containerColor = Color.Transparent)
        else
          ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = dim,
            supportingColor = dim,
            trailingIconColor = dim,
          ),
      modifier = Modifier.clickable(onClick = onClick).testTag("rack-row-${tagOf(piece.label)}"),
    )
  }
}

/** The row's second line: size, location, and anything wrong with its label or parent. */
private fun rowDetails(row: RackRow, f: UnitFormatter): String {
  val piece = row.piece
  val rough = piece.size.thickness is PieceThickness.Rough
  return buildList {
      add(piece.size.text(f) + if (rough) " rough" else "")
      if (piece.location.isNotBlank()) add(piece.location)
      piece.removed?.let { add("${it.reason.label()} ${formatDate(it.atMillis)}") }
      if (row.duplicateLabel) add("Another piece has this label; relabel one")
      if (row.missingParent) add("cut from a piece no longer in the file")
    }
    .joinToString(" · ")
}

@Composable
private fun RowTrailing(
  row: RackRow,
  onRelabelDone: () -> Unit,
  onLeftoversChecked: () -> Unit,
) {
  val piece = row.piece
  Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (piece.toRelabel) {
      TextButton(
        onClick = onRelabelDone,
        modifier = Modifier.testTag("rack-relabel-done-${tagOf(piece.label)}"),
      ) {
        Text("Done")
      }
    }
    if (piece.checkLeftovers) {
      TextButton(
        onClick = onLeftoversChecked,
        modifier = Modifier.testTag("rack-leftovers-checked-${tagOf(piece.label)}"),
      ) {
        Text("Checked")
      }
    }
    val verdict = row.check.verdict
    if (verdict != Verdict.WORTH_KEEPING && piece.removed == null) {
      FlagIcon(Res.drawable.ic_warning, verdict.label(), "rack-mark-${tagOf(piece.label)}")
    }
    val bf = piece.size.boardFeet()
    Text(formatBoardFeet(bf))
    piece.pricePerBoardFoot?.let {
      Text(formatMoney(valueOf(bf, it)))
    }
  }
}

/**
 * One wood: its swatch, name, how many pieces of it are in the rack and their board feet and value,
 * a mark when Review lists any of them, and whether its pieces are shown.
 */
@Composable
internal fun WoodRow(group: WoodGroup, open: Boolean, onClick: () -> Unit) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    modifier = Modifier.fillMaxWidth(),
  ) {
    ListItem(
      leadingContent = { ColorSwatch(group.wood?.raw?.base) },
      headlineContent = { Text(group.woodName) },
      supportingContent = {
        val relabel = if (group.relabelCount > 0) " · ${group.relabelCount} to relabel" else ""
        Text(pieces(group.total.pieces) + relabel)
      },
      trailingContent = {
        Row(
          horizontalArrangement = Arrangement.spacedBy(Spacing.md),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (group.reviewCount > 0) {
            FlagIcon(
              Res.drawable.ic_warning,
              "${pieces(group.reviewCount)} to review",
              "rack-wood-mark-${group.woodId}",
            )
          }
          Text(
            amount(group.total),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("rack-total-${group.woodId}"),
          )
          Icon(
            painterResource(if (open) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more),
            contentDescription = if (open) "Hide pieces" else "Show pieces",
          )
        }
      },
      colors = ListItemDefaults.colors(containerColor = Color.Transparent),
      modifier = Modifier.clickable(onClick = onClick).testTag("rack-wood-${group.woodId}"),
    )
  }
}

/** Board feet, and the value when any piece has a price. */
private fun amount(t: WoodTotal): String =
  formatBoardFeet(t.boardFeet) + (t.value?.let { " ${formatMoney(it)}" } ?: "")

@Composable
internal fun Totals(totals: RackTotals) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    verticalAlignment = Alignment.CenterVertically,
    modifier =
      Modifier.padding(bottom = Spacing.lg, end = if (isNarrow()) FLOATING_BUTTON_ROOM else 0.dp),
  ) {
    Text("Totals", style = MaterialTheme.typography.titleSmall)
    Text(
      "All ${pieces(totals.all.pieces)} ${amount(totals.all)}",
      modifier = Modifier.testTag("rack-total-all"),
    )
  }
}
