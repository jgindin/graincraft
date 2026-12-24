package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.convertPattern
import com.jaygindin.graincraft.core.design.kind
import com.jaygindin.graincraft.core.design.modes

/**
 * Changes the pattern to [kind], keeping the woods, as one undo step. A pattern the board's grain
 * can't be built in switches the board to the grain it needs in the same step.
 */
fun EditorViewModel.choosePattern(kind: PatternKind) {
  edit {
    it.copy(
      grainMode = kind.grainFor(it.grainMode),
      pattern = convertPattern(it.pattern, kind),
    )
  }
}

/**
 * The pattern card, the picker dialog while it is open, and the confirmation that choosing a
 * pattern the board's grain can't make needs: nothing changes until it is confirmed.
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
          design.grainMode !in kind.modes -> asking = kind
          else -> viewModel.choosePattern(kind)
        }
      },
      onDismiss = { picking = false },
    )
  }
  asking?.let { kind ->
    GrainSwitchDialog(
      kind.modes.first(),
      kind.patternSwitchMessage(),
      onConfirm = {
        asking = null
        viewModel.choosePattern(kind)
      },
      onCancel = { asking = null },
    )
  }
}
