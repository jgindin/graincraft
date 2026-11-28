package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.convertPattern
import com.jaygindin.graincraft.core.design.endGrainOnly
import com.jaygindin.graincraft.core.design.kind

/**
 * Changes the pattern to [kind], keeping the woods, as one undo step. An end-grain-only pattern
 * switches the board to end grain in the same step.
 */
fun EditorViewModel.choosePattern(kind: PatternKind) {
  edit {
    it.copy(
      grainMode = if (kind.endGrainOnly) GrainMode.END_GRAIN else it.grainMode,
      pattern = convertPattern(it.pattern, kind),
    )
  }
}

/**
 * The pattern card, the picker dialog while it is open, and the confirmation that choosing an
 * end-grain-only pattern on an edge-grain board needs: nothing changes until it is confirmed.
 */
@Composable
internal fun PatternChoice(state: EditorState, viewModel: EditorViewModel) {
  var picking by remember { mutableStateOf(false) }
  var asking by remember { mutableStateOf<PatternKind?>(null) }
  val design = state.design
  PatternCard(
    kind = design.pattern.kind,
    layout = (state.compile as? CompileResult.Ok)?.compiled?.layout,
    woods = state.woods,
    onChange = { picking = true },
  )
  if (picking) {
    PatternPickerDialog(
      current = design.pattern.kind,
      grainMode = design.grainMode,
      woods = state.woods,
      designKey = design.id to design.revision,
      thumbnails = viewModel.patternThumbnails,
      onChoose = { kind ->
        picking = false
        when {
          kind == design.pattern.kind -> Unit
          kind.endGrainOnly && design.grainMode == GrainMode.EDGE_GRAIN -> asking = kind
          else -> viewModel.choosePattern(kind)
        }
      },
      onDismiss = { picking = false },
    )
  }
  asking?.let { kind ->
    EndGrainSwitchDialog(
      kind,
      onConfirm = {
        asking = null
        viewModel.choosePattern(kind)
      },
      onCancel = { asking = null },
    )
  }
}

@Composable
private fun EndGrainSwitchDialog(kind: PatternKind, onConfirm: () -> Unit, onCancel: () -> Unit) {
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text("Switch to end grain?") },
    text = {
      Text(
        "A ${kind.title.lowercase()} needs end-to-end glue joints, which only an end-grain board " +
          "can make. The board will switch to end grain. You can undo the switch.",
      )
    },
    confirmButton = {
      TextButton(onClick = onConfirm, modifier = Modifier.testTag("grain-switch-confirm")) {
        Text("Switch to end grain")
      }
    },
    dismissButton = {
      TextButton(onClick = onCancel, modifier = Modifier.testTag("grain-switch-cancel")) {
        Text("Cancel")
      }
    },
  )
}
