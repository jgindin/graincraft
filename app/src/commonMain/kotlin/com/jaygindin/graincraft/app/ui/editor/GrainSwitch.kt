package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.convertPattern
import com.jaygindin.graincraft.core.design.kind
import com.jaygindin.graincraft.core.design.modes
import kotlinx.coroutines.flow.update

/** The grain as a sentence names it, as in "Switch to face grain". */
internal val GrainMode.grainName: String
  get() =
    when (this) {
      GrainMode.EDGE_GRAIN -> "edge grain"
      GrainMode.FACE_GRAIN -> "face grain"
      GrainMode.END_GRAIN -> "end grain"
    }

/**
 * The grain a board in [current] grain takes when it is changed to this pattern: its own when the
 * pattern can be built in it, otherwise the one grain the pattern allows. Only stripes allow more
 * than one, and stripes allow every grain.
 */
internal fun PatternKind.grainFor(current: GrainMode): GrainMode =
  if (current in modes) current else modes.first()

/** Why this pattern can't be built in [mode], as its picker card says. */
internal fun PatternKind.heldBackReason(mode: GrainMode): String =
  if (this == PatternKind.BOOKMATCH) {
    "Face grain only: a bookmatch shows the wide faces of one resawn board"
  } else {
    "End grain only: ${mode.aBoardOf} ${title.lowercase()} " +
      "needs end-to-end glue joints, which fail"
  }

/** The grain as it describes a board, with its article, as in "an edge-grain board". */
private val GrainMode.aBoardOf: String
  get() =
    when (this) {
      GrainMode.EDGE_GRAIN -> "an edge-grain"
      GrainMode.FACE_GRAIN -> "a face-grain"
      GrainMode.END_GRAIN -> "an end-grain"
    }

/** What choosing this pattern in the picker does to a board whose grain can't build it. */
internal fun PatternKind.patternSwitchMessage(): String {
  val target = modes.first()
  val why =
    if (this == PatternKind.BOOKMATCH) "shows the wide faces of one resawn board"
    else "needs end-to-end glue joints"
  return "A ${title.lowercase()} $why, which only ${target.aBoardOf} board " +
    "can make. The board will switch to ${target.grainName}. You can undo the switch."
}

/** What picking [target] grain does to a board in this pattern, which that grain can't build. */
internal fun PatternKind.grainSwitchMessage(target: GrainMode): String =
  "${target.aBoardOf.replaceFirstChar { it.uppercase() }} board can't be a ${title.lowercase()}, so " +
    "the pattern will be replaced with stripes in the same woods. You can undo the switch."

/**
 * Asks before the board switches to [target] grain; [message] says what else changes with it.
 * Nothing changes until it is confirmed.
 */
@Composable
internal fun GrainSwitchDialog(
  target: GrainMode,
  message: String,
  onConfirm: () -> Unit,
  onCancel: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text("Switch to ${target.grainName}?") },
    text = { Text(message) },
    confirmButton = {
      TextButton(onClick = onConfirm, modifier = Modifier.testTag("grain-switch-confirm")) {
        Text("Switch to ${target.grainName}")
      }
    },
    dismissButton = {
      TextButton(onClick = onCancel, modifier = Modifier.testTag("grain-switch-cancel")) {
        Text("Cancel")
      }
    },
  )
}

/**
 * Switches grain at once, unless [mode] can't build the pattern and it would have to be replaced:
 * then it asks, and [confirmGrainSwitch] makes the switch.
 */
fun EditorViewModel.requestGrainMode(mode: GrainMode) {
  val design = mutable.value.design
  if (mode == design.grainMode) return
  if (mode !in design.pattern.kind.modes) {
    mutable.update { it.copy(pendingGrainSwitch = mode) }
  } else {
    edit { it.copy(grainMode = mode) }
  }
}

/**
 * Switches to [mode], which the switch asked about, with the pattern made stripes in the same
 * woods, as one undo step.
 */
fun EditorViewModel.confirmGrainSwitch(mode: GrainMode) {
  if (mutable.value.pendingGrainSwitch != mode) return
  mutable.update { it.copy(pendingGrainSwitch = null) }
  edit { it.copy(grainMode = mode, pattern = convertPattern(it.pattern, PatternKind.STRIPES)) }
}

fun EditorViewModel.cancelGrainSwitch() {
  mutable.update { it.copy(pendingGrainSwitch = null) }
}
