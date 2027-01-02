package com.gindin.graincraft.app.ui.lumber

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.stock.BoardBuild
import com.gindin.graincraft.core.stock.BuildPiece
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.stripCount

/**
 * Asks before [build] is marked as built, which nothing takes back. Each piece it still holds has
 * to be settled first: its cuts recorded, or the piece released. Strips that no piece in the list
 * gave are from lumber that was never in it, and keep nothing waiting.
 */
@Composable
internal fun MarkBuiltDialog(
  name: String,
  build: BoardBuild,
  rack: Rack,
  onRecord: (String) -> Unit,
  onRelease: (String) -> Unit,
  onMark: () -> Unit,
  onDismiss: () -> Unit,
) {
  val pieces = rack.pieces.associateBy { it.id }
  val held =
    build.pieces.filterValues { it.isClaim }.toList().sortedBy { (id, _) -> pieces[id]?.label }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Mark $name as built?") },
    text = {
      ScrollingColumn("built-scrollbar", verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(
          if (held.isEmpty()) "It holds no lumber. You can start it again to make another."
          else "First record the cuts of these pieces, or release them.",
          modifier = Modifier.testTag("built-text"),
        )
        held.forEach { (id, claim) -> HeldPiece(id, pieces[id], claim, onRecord, onRelease) }
      }
    },
    confirmButton = {
      TextButton(
        enabled = held.isEmpty(),
        onClick = onMark,
        modifier = Modifier.testTag("built-confirm"),
      ) {
        Text("Mark as built")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("built-cancel")) {
        Text("Cancel")
      }
    },
  )
}

/** @param piece null when a hand edit took it out of the file; it can then only be released. */
@Composable
private fun HeldPiece(
  id: String,
  piece: StockPiece?,
  claim: BuildPiece,
  onRecord: (String) -> Unit,
  onRelease: (String) -> Unit,
) {
  val strips = stripCount(claim.sections.sumOf { it.strips.size })
  val label = piece?.label?.toString() ?: "A piece no longer in the file"
  Column(Modifier.testTag("built-piece-$id")) {
    Text("$label · $strips", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
      if (piece != null && piece.removed == null) {
        TextButton(
          onClick = { onRecord(id) },
          modifier = Modifier.testTag("built-record-$id"),
        ) {
          Text("Record cuts")
        }
      }
      TextButton(
        onClick = { onRelease(id) },
        modifier = Modifier.testTag("built-release-$id"),
      ) {
        Text("Release")
      }
    }
  }
}
