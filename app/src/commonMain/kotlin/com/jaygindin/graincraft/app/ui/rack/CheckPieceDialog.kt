package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.components.FormDialog
import com.jaygindin.graincraft.app.ui.components.ScrollingColumn
import com.jaygindin.graincraft.app.ui.editor.SpeciesDropdown
import com.jaygindin.graincraft.app.ui.theme.Spacing

/**
 * "I'm holding a piece of walnut this big": the wood, the size fields and the live verdict, adding
 * nothing. **Add to Lumber Rack…** opens Add with what was typed.
 */
@Composable
internal fun CheckPieceDialog(
  state: RackUiState.Ready,
  onAddToRack: (PieceDraft) -> Unit,
  onDismiss: () -> Unit,
) {
  val form = remember { PieceForm(PieceDraft()) }
  FormDialog(
    title = "Check a piece",
    maxWidth = 640.dp,
    dismissLabel = "Close",
    dismissTag = "check-close",
    onDismiss = onDismiss,
    confirm = {
      OutlinedButton(
        onClick = { onAddToRack(form.draft()) },
        modifier = Modifier.testTag("check-add-to-rack"),
      ) {
        Text("Add to Lumber Rack…")
      }
    },
  ) {
    ScrollingColumn("check-scrollbar", verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
      SpeciesDropdown(
        "Wood",
        state.woods,
        form.woodId,
        grainMode = null,
        tag = "piece-wood",
        modifier = Modifier.fillMaxWidth(),
      ) {
        form.woodId = it
      }
      PieceSizeFields(
        form,
        VerdictInputs(state.woods.byId(form.woodId), state.profile),
      )
    }
  }
}
