package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.gindin.graincraft.app.ui.rack.CutForm
import com.gindin.graincraft.app.ui.rack.CutFormDialog
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.nextChildren

/**
 * Asks what came out of a piece a board holds: the Cut dialog's form, filled in from the plan. The
 * leftovers show the labels that [rack] will give them.
 *
 * @param onRecord records the cuts, or returns false when the rack has changed so that it can't.
 */
@Composable
internal fun RecordCutsDialog(
  cut: CutToRecord,
  rack: Rack,
  onRecord: (RecordedCuts) -> Boolean,
  onDismiss: () -> Unit,
) {
  val form = remember(cut) { CutForm(cut.piece, cut.leftovers, cut.strips) }
  CutFormDialog(
    title = "Record cuts of ${cut.piece.label}",
    form = form,
    labels = rack.nextChildren(cut.piece.label, form.kept.size),
    onSave = { if (onRecord(form.recorded())) onDismiss() },
    onDismiss = onDismiss,
  )
}
