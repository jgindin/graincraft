package com.jaygindin.graincraft.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import com.jaygindin.graincraft.app.sync.JoinPreview
import com.jaygindin.graincraft.app.sync.ShopChoice
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.components.ScrollingColumn
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.sync.FieldChoice

/** Says what connecting will combine before it does, and asks what only the owner can decide. */
@Composable
internal fun JoinDialog(
  preview: JoinPreview,
  onConnect: (ShopChoice) -> Unit,
  onCancel: () -> Unit,
) {
  val asks = preview.shopDifferences.isNotEmpty()
  var shop by remember(preview) { mutableStateOf(preview.shopChoice.takeIf { !asks }) }
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text("Connect to Google Drive?") },
    text = {
      ScrollingColumn("join-scrollbar", verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(combinedText(preview, LocalHostDevice.current.word))
        if (asks) ShopQuestion(preview.shopDifferences, shop) { shop = it }
      }
    },
    confirmButton = {
      Button(
        onClick = { shop?.let(onConnect) },
        enabled = shop != null,
        modifier = Modifier.testTag("join-connect"),
      ) {
        Text("Connect")
      }
    },
    dismissButton = {
      TextButton(onClick = onCancel, modifier = Modifier.testTag("join-cancel")) { Text("Cancel") }
    },
  )
}

/** Speaks of the boards, or of the rack when only the racks have something on both sides. */
internal fun combinedText(preview: JoinPreview, device: String): String {
  val rack = preview.rack
  val onlyRacks = (preview.boardsHere == 0 || preview.boardsThere == 0) && rack.here > 0
  val combined =
    if (onlyRacks && rack.there > 0)
      "Drive has ${rackPieces(rack.there)} and this $device has ${rack.here}. " +
        "They will be combined."
    else boardsText(preview, device)
  return when (rack.relabelled) {
    0 -> combined
    1 -> "$combined 1 rack piece will need a new label."
    else -> "$combined ${rackPieces(rack.relabelled)} will need new labels."
  }
}

private fun rackPieces(n: Int) = if (n == 1) "1 rack piece" else "$n rack pieces"

private fun boardsText(preview: JoinPreview, device: String): String {
  val there = preview.boardsThere
  val boards = if (there == 1) "1 board" else "$there boards"
  return "Drive has $boards and this $device has ${preview.boardsHere}. They will be combined."
}

@Composable
private fun ShopQuestion(
  differences: List<FieldChoice>,
  chosen: ShopChoice?,
  onChoose: (ShopChoice) -> Unit,
) {
  val device = LocalHostDevice.current.word
  Text("The shop setups differ. Which one do you want on all your devices?")
  Column(modifier = Modifier.selectableGroup()) {
    ShopOption("This $device's", chosen == ShopChoice.THIS_DEVICE, "join-shop-here") {
      onChoose(ShopChoice.THIS_DEVICE)
    }
    ShopOption("Google Drive's", chosen == ShopChoice.REMOTE, "join-shop-drive") {
      onChoose(ShopChoice.REMOTE)
    }
  }
  Differences(differences)
  Text(
    "The other one is kept in the data folder on this $device.",
    style = MaterialTheme.typography.bodySmall,
  )
}

@Composable
private fun ShopOption(label: String, selected: Boolean, tag: String, onSelect: () -> Unit) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier =
      Modifier.fillMaxWidth()
        .selectable(selected, role = Role.RadioButton, onClick = onSelect)
        .padding(vertical = Spacing.sm)
        .testTag(tag),
  ) {
    RadioButton(selected, onClick = null)
    Text(label, Modifier.padding(start = Spacing.sm), style = MaterialTheme.typography.bodyLarge)
  }
}

@Composable
private fun Differences(differences: List<FieldChoice>) {
  val formatter = LocalUnitFormatter.current
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    DifferenceRow("", "This ${LocalHostDevice.current.word}", "Google Drive", header = true)
    for (difference in differences) {
      val (here, there) = fieldValues(difference, formatter)
      DifferenceRow(fieldLabel(difference.path), here, there)
    }
  }
}

@Composable
private fun DifferenceRow(name: String, here: String, there: String, header: Boolean = false) {
  val style =
    if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium
  Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Text(name, Modifier.weight(2f), style = style)
    Text(here, Modifier.weight(1f), style = style)
    Text(there, Modifier.weight(1f), style = style)
  }
}
