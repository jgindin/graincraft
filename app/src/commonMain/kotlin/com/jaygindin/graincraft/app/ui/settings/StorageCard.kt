package com.jaygindin.graincraft.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.platform.Clock
import com.jaygindin.graincraft.app.sync.Connecting
import com.jaygindin.graincraft.app.sync.Storage
import com.jaygindin.graincraft.app.sync.StorageState
import com.jaygindin.graincraft.app.sync.SyncProgress
import com.jaygindin.graincraft.app.sync.SyncStatus
import com.jaygindin.graincraft.app.ui.theme.Spacing
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_folder_open
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource

private const val GOOGLE_CONNECTIONS = "https://myaccount.google.com/connections"
private val CLOCK_STEP = 15.seconds

/**
 * Where the boards and settings are kept, and how syncing them stands.
 *
 * @param dataFolder where the files are, or null where the owner cannot get to them.
 */
@Composable
internal fun StorageCard(
  storage: Storage,
  clock: Clock,
  dataFolder: String?,
  onOpenFolder: () -> Unit,
  onOpenPage: (String) -> Unit,
) {
  val device = LocalHostDevice.current.word
  val state by storage.state.collectAsState()
  val connecting = state.connecting
  val busy = connecting == Connecting.SigningIn || connecting == Connecting.Reading
  val drive = state.account != null || busy || connecting is Connecting.Asking
  SettingsCard("Storage") {
    Column(modifier = Modifier.selectableGroup()) {
      Choice("This $device only", !drive, enabled = true, "storage-local", storage::disconnect)
      Choice("Google Drive", drive, state.available, "storage-drive") {
        if (!drive) storage.connect()
      }
      DriveDetails {
        if (state.account == null) NotConnected(state)
        else Connected(state, storage, clock, onOpenPage)
        ConnectingNow(connecting, storage::cancel)
      }
    }
    if (state.account != null) DeviceName(state, storage::rename)
    if (dataFolder != null) DataFolder(dataFolder, onOpenFolder)
  }
  if (connecting is Connecting.Asking) {
    JoinDialog(connecting.preview, onConnect = storage::confirm, onCancel = storage::cancel)
  }
}

@Composable
private fun Choice(
  label: String,
  selected: Boolean,
  enabled: Boolean,
  tag: String,
  onSelect: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier =
      Modifier.fillMaxWidth()
        .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
        .padding(vertical = Spacing.xs)
        .testTag(tag),
  ) {
    RadioButton(selected, onClick = null, enabled = enabled)
    Text(label, Modifier.padding(start = Spacing.sm), style = MaterialTheme.typography.bodyLarge)
  }
}

/** Lined up with the label of the choice above. */
@Composable
private fun DriveDetails(content: @Composable ColumnScope.() -> Unit) {
  Column(
    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    modifier = Modifier.padding(start = Spacing.xl + Spacing.sm),
    content = content,
  )
}

@Composable
private fun Detail(
  text: String,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = color)
}

@Composable
private fun NotConnected(state: StorageState) {
  Detail(
    if (state.available)
      "Keeps your boards, custom woods and shop setup the same on all your devices"
    else "This build can't connect to Google Drive",
  )
}

/** Signing in, or why it did not work. */
@Composable
private fun ConnectingNow(connecting: Connecting?, onCancel: () -> Unit) {
  when (connecting) {
    Connecting.SigningIn,
    Connecting.Reading ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        val signingIn = connecting == Connecting.SigningIn
        Detail(
          if (signingIn) LocalHostDevice.current.signingIn else "Reading Google Drive",
          Modifier.weight(1f),
        )
        Action("Cancel", "storage-cancel", enabled = true, onCancel)
      }
    is Connecting.Failed ->
      Detail(
        failureText(connecting.why, LocalHostDevice.current.word),
        color = MaterialTheme.colorScheme.error,
      )
    is Connecting.Asking,
    null -> {}
  }
}

@Composable
private fun Connected(
  state: StorageState,
  storage: Storage,
  clock: Clock,
  onOpenPage: (String) -> Unit,
) {
  val progress by storage.syncing.progress.collectAsState()
  val signedIn = "Signed in as ${state.account}"
  if (state.available) StatusRow(signedIn, progress, storage, clock)
  else {
    Detail(signedIn)
    Detail("This build can't connect to Google Drive")
  }
  val status = progress.status
  if (status is SyncStatus.UpToDate)
    problemTexts(status.problems).forEach { Detail(it, color = MaterialTheme.colorScheme.error) }
  if (state.signInInFile)
    Detail(
      "This computer has no password store, so your sign-in is kept in a file only you can read",
    )
  CompactButton(
    onClick = { onOpenPage(GOOGLE_CONNECTIONS) },
    tag = "storage-google-account",
    // Without the usual inset, so it lines up with the text above.
    inset = 0.dp,
  ) {
    Text("Manage access in your Google account")
  }
}

@Composable
private fun StatusRow(signedIn: String, progress: SyncProgress, storage: Storage, clock: Clock) {
  val device = LocalHostDevice.current.word
  // So that "2 minutes ago" keeps counting while nothing else happens.
  val now by
    produceState(clock(), progress) {
      while (true) {
        value = clock()
        delay(CLOCK_STEP)
      }
    }
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Detail(signedIn)
      Detail(statusText(progress, now, device), Modifier.testTag("storage-status"))
    }
    if (!progress.elsewhere)
      when (progress.status) {
        SyncStatus.SignInAgain ->
          Action("Sign in", "storage-sign-in", enabled = true, storage::connect)
        SyncStatus.FolderMissing -> {
          Action("Upload it again", "storage-upload", true, storage.syncing::uploadAgain)
          Action("Use this $device only", "storage-leave", true, storage::disconnect)
        }
        else ->
          Action(
            "Sync now",
            "storage-sync",
            enabled = progress.status != SyncStatus.Syncing,
            storage.syncing::syncNow,
          )
      }
  }
}

@Composable
private fun Action(label: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
  CompactButton(onClick, tag, enabled) { Text(label) }
}

@Composable
private fun DeviceName(state: StorageState, onRename: (String) -> Unit) {
  OutlinedTextField(
    value = state.enteredName ?: state.computerName,
    onValueChange = onRename,
    label = { Text("This device's name") },
    placeholder = { Text(state.computerName) },
    supportingText = { Text("Added to a board's name when two devices changed the same board") },
    singleLine = true,
    modifier = Modifier.fillMaxWidth().testTag("storage-device-name"),
  )
}

@Composable
private fun DataFolder(dataFolder: String, onOpenFolder: () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
      Detail("Saved in")
      Text(dataFolder, style = MaterialTheme.typography.bodyLarge)
    }
    CompactButton(onOpenFolder, "settings-open-folder") {
      Icon(painterResource(Res.drawable.ic_folder_open), contentDescription = null)
      Spacer(Modifier.width(Spacing.sm))
      Text("Open folder")
    }
  }
}
