package com.gindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.loseClaims

/**
 * Takes a piece out of the rack with a reason and an optional note. The piece stays in the file, so
 * its label is never handed out again.
 *
 * @param usedBy the board in progress that holds the piece, and then needs its strips from others.
 */
@Composable
internal fun RemoveDialog(
  piece: StockPiece,
  usedBy: PieceUse?,
  changes: RackChanges,
  onDismiss: () -> Unit,
) {
  var reason by remember { mutableStateOf(RemovalReason.USED) }
  var note by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Remove ${piece.label}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
          "${piece.label} leaves the rack. Its label is never handed out again, so a pencil " +
            "mark on the board can't point to another piece.",
          modifier = Modifier.testTag("remove-text"),
        )
        if (usedBy != null) {
          Text(
            "It is in use for ${usedBy.name}, which will need its strips from other lumber.",
            modifier = Modifier.testTag("remove-in-use"),
          )
        }
        Column(modifier = Modifier.selectableGroup()) {
          RemovalReason.entries.forEach { r ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier =
                Modifier.fillMaxWidth()
                  .selectable(
                    selected = r == reason,
                    onClick = { reason = r },
                    role = Role.RadioButton,
                  )
                  .testTag("remove-reason-${r.name.lowercase()}"),
            ) {
              RadioButton(selected = r == reason, onClick = null)
              Text(r.label(), modifier = Modifier.padding(start = Spacing.sm))
            }
          }
        }
        TextEntry("Note", note, "remove-note") { note = it }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          changes.update {
            it
              .loseClaims(piece.id, LostReason.REMOVED)
              .remove(piece.id, reason, note.trim(), changes.now())
          }
          onDismiss()
        },
        modifier = Modifier.testTag("remove-confirm"),
      ) {
        Text("Remove")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
