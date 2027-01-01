package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.ui.rack.CutFormDialog

/**
 * The dialog of [recorder], while it is open. It closes once a sync has changed what it is about,
 * or the rack is locked. When only the labels have moved on it stays, and shows the new ones.
 */
@Composable
internal fun RecordCuts(recorder: CutRecorder) {
  val recording by recorder.recording.collectAsState()
  val load by recorder.rack.collectAsState()
  val cut = recording ?: return
  val rack = (load as? RackLoad.Ready)?.rack
  val labels = rack?.takeIf(cut::standsIn)?.let(cut::labelsIn)
  if (labels == null) {
    LaunchedEffect(cut) { recorder.close() }
    return
  }
  RecordCutsDialog(cut, labels, onSave = { recorder.save(cut, labels) }, recorder::close)
}

/** Asks what came out of a piece a board holds: the Cut dialog's form, filled in from the plan. */
@Composable
internal fun RecordCutsDialog(
  cut: CutToRecord,
  labels: CutLabels,
  onSave: () -> Unit,
  onDismiss: () -> Unit,
) {
  CutFormDialog(
    title = "Record cuts of ${labels.piece}",
    form = cut.form,
    label = labels.piece,
    labels = labels.leftovers,
    onSave = onSave,
    onDismiss = onDismiss,
  )
}
