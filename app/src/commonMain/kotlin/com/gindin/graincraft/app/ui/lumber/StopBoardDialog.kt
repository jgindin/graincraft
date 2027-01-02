package com.gindin.graincraft.app.ui.lumber

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** Asks before the board called [name] is stopped. */
@Composable
internal fun StopBoardDialog(name: String, onStop: () -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Stop $name?") },
    text = { Text("Its lumber is released. Pieces already cut stay cut.") },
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
