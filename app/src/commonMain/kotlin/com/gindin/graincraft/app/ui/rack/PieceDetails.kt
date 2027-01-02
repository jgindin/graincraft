package com.gindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.ScreenDialog
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.components.isNarrow
import com.gindin.graincraft.app.ui.library.formatDate
import com.gindin.graincraft.app.ui.lumber.StopBoardDialog
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.Verdict
import com.gindin.graincraft.core.stock.headline
import com.gindin.graincraft.core.stock.lines
import com.gindin.graincraft.core.stock.text

/**
 * One piece over the screen: its fields, what the check makes of it, and where it was cut from. A
 * piece in the rack can be edited, cut or removed, and one the check doesn't call worth keeping can
 * be kept anyway (or no longer); a removed piece can be restored.
 */
@Composable
internal fun PieceDetails(
  row: RackRow,
  rack: Rack,
  actions: PieceActions,
  onDismiss: () -> Unit,
) {
  if (isNarrow()) {
    ScreenDialog(
      title = titleOf(row),
      dismissLabel = "Close",
      dismissTag = "piece-close",
      onDismiss = onDismiss,
      buttons = { PieceButtons(row, actions) },
    ) {
      ScrollingColumn("piece-details-scrollbar") { PieceFacts(row, rack, actions) }
    }
  } else {
    AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(titleOf(row)) },
      text = { PieceFacts(row, rack, actions) },
      confirmButton = {
        TextButton(onClick = onDismiss, modifier = Modifier.testTag("piece-close")) {
          Text("Close")
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
          PieceButtons(row, actions)
        }
      },
    )
  }
}

/** The same beside the list, or a hint while [row] is null. */
@Composable
internal fun PiecePane(
  row: RackRow?,
  rack: Rack,
  actions: PieceActions?,
  modifier: Modifier = Modifier,
) {
  Card(
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = modifier.testTag("piece-pane"),
  ) {
    if (row == null || actions == null) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        Text(
          "Choose a piece",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("piece-none"),
        )
      }
    } else {
      Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        modifier = Modifier.padding(Spacing.lg),
      ) {
        Text(titleOf(row), style = MaterialTheme.typography.titleLarge)
        ScrollingColumn("piece-details-scrollbar", Modifier.weight(1f)) {
          PieceFacts(row, rack, actions)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
          PieceButtons(row, actions)
        }
      }
    }
  }
}

private fun titleOf(row: RackRow) = "${row.piece.label} · ${row.woodName}"

@Composable
private fun PieceFacts(row: RackRow, rack: Rack, actions: PieceActions) {
  val piece = row.piece
  Column(
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    modifier = Modifier.testTag("piece-details"),
  ) {
    fieldLines(row, rack).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    VerdictLines(row)
    if (piece.removed == null && (row.check.verdict != Verdict.WORTH_KEEPING || piece.keptAnyway)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier.toggleable(
              value = piece.keptAnyway,
              role = Role.Checkbox,
              onValueChange = actions.onKeepAnyway,
            )
            .testTag("piece-keep-anyway"),
      ) {
        Checkbox(checked = piece.keptAnyway, onCheckedChange = null)
        Text("Keep anyway", modifier = Modifier.padding(start = Spacing.sm))
      }
    }
    if (piece.checkLeftovers) CheckLeftovers(actions.onLeftoversChecked)
    row.usedBy?.let { InUse(it, actions) }
  }
}

@Composable
private fun CheckLeftovers(onChecked: () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
      CHECK_LEFTOVERS,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
    TextButton(onClick = onChecked, modifier = Modifier.testTag("piece-leftovers-checked")) {
      Text("Checked")
    }
  }
}

/**
 * The board that holds the piece, and the way to it or to have the piece back. A board whose design
 * is gone can't be opened, so it is stopped from here. Nothing stops it by itself, because the
 * design may be in the trash, or on its way from another device.
 */
@Composable
private fun InUse(use: PieceUse, actions: PieceActions) {
  var stopping by rememberSaveable(use.buildId) { mutableStateOf(false) }
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    Text(
      inUseText(use),
      style = MaterialTheme.typography.titleSmall,
      modifier = Modifier.testTag("piece-in-use"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
      val designId = use.designId
      if (designId == null) PieceButton("Stop", "piece-stop-board") { stopping = true }
      else PieceButton("Open board", "piece-open-board") { actions.onOpenBoard(designId) }
      PieceButton("Release", "piece-release", onClick = actions.onRelease)
    }
  }
  // Not once the design is back, as the board can be opened then.
  if (stopping && use.designId == null) {
    StopBoardDialog(
      use.name,
      use.hasCuts,
      onStop = { actions.onStopBoard(use.buildId) },
      onDismiss = { stopping = false },
    )
  }
}

@Composable
private fun PieceButtons(row: RackRow, actions: PieceActions) {
  if (row.piece.removed == null) {
    PieceButton("Remove", "piece-remove", onClick = actions.onRemove)
    PieceButton("Cut", "piece-cut", onClick = actions.onCut)
    PieceButton("Edit", "piece-edit", onClick = actions.onEdit)
  } else {
    PieceButton("Restore", "piece-restore", onClick = actions.onRestore)
  }
}

@Composable
private fun PieceButton(
  label: String,
  tag: String,
  onClick: () -> Unit,
) {
  OutlinedButton(onClick = onClick, modifier = Modifier.testTag(tag)) {
    Text(label)
  }
}

@Composable
private fun fieldLines(row: RackRow, rack: Rack): List<String> {
  val f = LocalUnitFormatter.current
  val piece = row.piece
  val parent = piece.parentId?.let { id -> rack.pieces.firstOrNull { it.id == id } }
  val children = rack.pieces.filter { it.parentId == piece.id }.sortedBy { it.label }
  val rough = piece.size.thickness is PieceThickness.Rough
  return buildList {
    add("Size: ${piece.size.text(f)}${if (rough) ", rough" else ", surfaced"}")
    if (piece.location.isNotBlank()) add("Where: ${piece.location}")
    piece.pricePerBoardFoot?.let { add("Price: ${formatMoney(it)} / BF") }
    if (piece.note.isNotBlank()) add("Note: ${piece.note}")
    add("Added ${formatDate(piece.addedAtMillis)}")
    when {
      parent != null -> add("Cut from ${parent.label}")
      piece.parentId != null -> add("Cut from a piece no longer in the file")
    }
    if (children.isNotEmpty()) add("Cut into ${children.joinToString { it.label.toString() }}")
    if (piece.toRelabel) add("Relabel this board: ${piece.relabelText()}")
    if (row.duplicateLabel) add("Another piece has this label; relabel one")
    piece.removed?.let {
      add(
        "Removed ${formatDate(it.atMillis)}: ${it.reason.label()}" +
          if (it.note.isBlank()) "" else ". ${it.note}",
      )
    }
  }
}

@Composable
private fun VerdictLines(row: RackRow) {
  val f = LocalUnitFormatter.current
  Column(modifier = Modifier.testTag("piece-verdict")) {
    Text(row.check.headline(f), style = MaterialTheme.typography.titleSmall)
    row.check.lines(row.wood?.name, f).forEach {
      Text(it, style = MaterialTheme.typography.bodyMedium)
    }
  }
}
