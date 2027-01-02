package com.gindin.graincraft.app.ui.lumber

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * Asks before the board called [name] is stopped.
 *
 * @param hasCuts whether cuts are recorded for it. The next start plans every strip afresh, and the
 *   owner who counts on those that are on the bench would cut them twice.
 */
@Composable
internal fun StopBoardDialog(
  name: String,
  hasCuts: Boolean,
  onStop: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Stop $name?") },
    text = {
      Text(
        "Its lumber is released. Pieces already cut stay cut." +
          if (hasCuts) " Strips already cut won't be counted if you start it again." else "",
      )
    },
    confirmButton = {
      TextButton(
        onClick = {
          onDismiss()
          onStop()
        },
        modifier = Modifier.testTag("board-stop-confirm"),
      ) {
        Text("Stop")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("board-stop-cancel")) {
        Text("Cancel")
      }
    },
  )
}
