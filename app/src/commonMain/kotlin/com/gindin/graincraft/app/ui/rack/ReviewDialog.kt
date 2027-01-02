package com.gindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.VerticalScrollIndicator
import com.gindin.graincraft.app.ui.components.WideDialogProperties
import com.gindin.graincraft.app.ui.components.wideDialog
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.headline
import com.gindin.graincraft.core.stock.lines
import com.gindin.graincraft.core.stock.text

/**
 * Every piece the check doesn't call worth keeping and that isn't kept anyway, with its verdict and
 * reasons, to remove as discarded or keep anyway one by one.
 */
@Composable
internal fun ReviewDialog(
  review: List<RackRow>,
  changes: RackChanges,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Review") },
    text = {
      if (review.isEmpty()) {
        Text("Nothing to review.", modifier = Modifier.testTag("review-empty"))
      } else {
        val listState = rememberLazyListState()
        Box(Modifier.heightIn(max = 560.dp)) {
          LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            modifier = Modifier.padding(end = Spacing.md),
          ) {
            items(review, key = { it.piece.id }) { row -> ReviewRow(row, changes) }
          }
          VerticalScrollIndicator(
            listState,
            Modifier.matchParentSize().wrapContentWidth(Alignment.End).testTag("review-scrollbar"),
          )
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("review-close")) {
        Text("Close")
      }
    },
    properties = WideDialogProperties,
    modifier = Modifier.wideDialog(720.dp),
  )
}

@Composable
private fun ReviewRow(row: RackRow, changes: RackChanges) {
  val f = LocalUnitFormatter.current
  val piece = row.piece
  val tag = tagOf(piece.label)
  Card(modifier = Modifier.fillMaxWidth()) {
    Column(
      verticalArrangement = Arrangement.spacedBy(Spacing.xs),
      modifier =
        Modifier.padding(Spacing.md)
          .semantics(mergeDescendants = true) {}
          .testTag("review-row-$tag"),
    ) {
      Text("${piece.label} · ${row.woodName}", style = MaterialTheme.typography.titleSmall)
      Text(piece.size.text(f), style = MaterialTheme.typography.bodyMedium)
      Text(row.check.headline(f), style = MaterialTheme.typography.bodyMedium)
      row.check.lines(row.wood?.name, f).forEach {
        Text(it, style = MaterialTheme.typography.bodySmall)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OutlinedButton(
          onClick = {
            changes.update { it.remove(piece.id, RemovalReason.DISCARDED, "", changes.now()) }
          },
          modifier = Modifier.testTag("review-remove-$tag"),
        ) {
          Text("Remove")
        }
        TextButton(
          onClick = { changes.update { it.keepAnyway(piece.id, true) } },
          modifier = Modifier.testTag("review-keep-$tag"),
        ) {
          Text("Keep anyway")
        }
      }
    }
  }
}
