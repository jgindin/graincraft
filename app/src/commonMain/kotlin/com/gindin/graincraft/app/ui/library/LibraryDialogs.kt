package com.gindin.graincraft.app.ui.library

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * Asks before the design of a board in progress is deleted: Undo brings the design back, but not
 * its hold on the lumber.
 */
@Composable
internal fun DeleteInProgressDialog(
  item: LibraryItem,
  onDelete: (String) -> Unit,
  onClose: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onClose,
    title = { Text("Delete ${item.name}?") },
    text = { Text("${item.name} is in progress. Its lumber will be released.") },
    confirmButton = {
      TextButton(
        onClick = {
          onClose()
          onDelete(item.id)
        },
        modifier = Modifier.testTag("delete-confirm"),
      ) {
        Text("Delete")
      }
    },
    dismissButton = {
      TextButton(onClick = onClose, modifier = Modifier.testTag("delete-cancel")) {
        Text("Cancel")
      }
    },
  )
}

@Composable
internal fun RenameDialog(
  item: LibraryItem,
  onRename: (String, String) -> Unit,
  onClose: () -> Unit,
) {
  var name by remember { mutableStateOf(item.name) }
  AlertDialog(
    onDismissRequest = onClose,
    title = { Text("Rename design") },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("rename-field"),
      )
    },
    confirmButton = {
      Button(
        onClick = {
          onRename(item.id, name)
          onClose()
        },
        enabled = name.isNotBlank(),
        modifier = Modifier.testTag("rename-confirm"),
      ) {
        Text("Rename")
      }
    },
    dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
  )
}
