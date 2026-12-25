package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.jaygindin.graincraft.core.stock.Rack

/** Every location a piece in the rack has had, removed pieces included, in alphabetical order. */
internal fun Rack.locations(): List<String> =
  pieces
    .map { it.location.trim() }
    .filter { it.isNotEmpty() }
    .distinct()
    .sortedWith(String.CASE_INSENSITIVE_ORDER)

/**
 * The location, offering the rack's earlier locations that contain what is typed, so a shelf is
 * named the same way each time.
 */
@OptIn(ExperimentalMaterial3Api::class) // ExposedDropdownMenuBox is still experimental
@Composable
internal fun LocationField(value: String, known: List<String>, onChange: (String) -> Unit) {
  var open by remember { mutableStateOf(false) }
  val matches = known.filter { it.contains(value.trim(), ignoreCase = true) && it != value }
  ExposedDropdownMenuBox(
    expanded = open && matches.isNotEmpty(),
    onExpandedChange = { open = it },
  ) {
    OutlinedTextField(
      value = value,
      onValueChange = {
        onChange(it)
        open = true
      },
      label = { Text("Location") },
      singleLine = true,
      modifier =
        Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
          .fillMaxWidth()
          .testTag("piece-location"),
    )
    ExposedDropdownMenu(
      expanded = open && matches.isNotEmpty(),
      onDismissRequest = { open = false },
    ) {
      matches.forEach { location ->
        DropdownMenuItem(
          text = { Text(location) },
          onClick = {
            onChange(location)
            open = false
          },
        )
      }
    }
  }
}
