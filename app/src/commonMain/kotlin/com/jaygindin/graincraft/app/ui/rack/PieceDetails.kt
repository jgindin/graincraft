package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.library.formatDate
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.stock.PieceThickness
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.headline
import com.jaygindin.graincraft.core.stock.lines

/** One piece: its fields, what the check makes of it, and where it was cut from. */
@Composable
internal fun PieceDetails(row: RackRow, rack: Rack, onEdit: () -> Unit, onDismiss: () -> Unit) {
  val piece = row.piece
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${piece.label} · ${row.woodName}") },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier.testTag("piece-details"),
      ) {
        fieldLines(row, rack).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Verdict(row)
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("piece-close")) { Text("Close") }
    },
    dismissButton = {
      if (piece.removed == null) {
        OutlinedButton(onClick = onEdit, modifier = Modifier.testTag("piece-edit")) {
          Text("Edit")
        }
      }
    },
  )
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
private fun Verdict(row: RackRow) {
  val f = LocalUnitFormatter.current
  Column(modifier = Modifier.testTag("piece-verdict")) {
    Text(row.check.headline(f), style = MaterialTheme.typography.titleSmall)
    row.check.lines(row.wood?.name, f).forEach {
      Text(it, style = MaterialTheme.typography.bodyMedium)
    }
  }
}
