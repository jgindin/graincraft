package com.gindin.graincraft.app.ui.lumber

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import com.gindin.graincraft.app.ui.theme.Spacing

/** That a board is being planned, and which piece is being tried; nothing until one is named. */
@Composable
internal fun CheckingRow(lumber: CheckingLumber, modifier: Modifier = Modifier) {
  val piece = lumber.trying ?: return
  Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.semantics(mergeDescendants = true) {}.testTag("lumber-checking"),
  ) {
    CircularProgressIndicator(Modifier.size(Spacing.xl))
    Text("Checking $piece", style = MaterialTheme.typography.bodyMedium)
  }
}
