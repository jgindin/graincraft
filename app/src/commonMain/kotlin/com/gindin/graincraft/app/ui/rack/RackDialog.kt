package com.gindin.graincraft.app.ui.rack

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.gindin.graincraft.app.ui.lumber.CutToRecord
import com.gindin.graincraft.app.ui.lumber.RecordCutsDialog
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.stock.leftoversChecked
import com.gindin.graincraft.core.stock.loseClaims

/** The dialog the Lumber screen has open. */
internal sealed interface RackDialog {
  data class Add(val draft: PieceDraft = PieceDraft()) : RackDialog

  data class Edit(val piece: StockPiece) : RackDialog

  data object Check : RackDialog

  /** For a piece no board holds. */
  data class Cut(val piece: StockPiece) : RackDialog

  /** For one that a board holds. */
  data class Record(val cut: CutToRecord) : RackDialog

  data class Remove(val piece: StockPiece) : RackDialog

  data object Review : RackDialog
}

/**
 * False once a sync has removed the piece the dialog is about, or changed the size being cut or
 * which board holds the piece.
 */
private fun RackDialog.fits(rack: Rack): Boolean {
  fun has(piece: StockPiece) = rack.inRack().any { it.id == piece.id }
  return when (this) {
    is RackDialog.Edit -> has(piece)
    is RackDialog.Remove -> has(piece)
    is RackDialog.Cut ->
      piece.id !in rack.claims() && rack.inRack().any { it.id == piece.id && it.size == piece.size }
    is RackDialog.Record -> cut.standsIn(rack)
    is RackDialog.Add,
    RackDialog.Check,
    RackDialog.Review -> true
  }
}

/** A piece's details close for the dialog they open, and stay open to restore or keep anyway. */
internal fun detailActions(
  row: RackRow,
  viewModel: RackViewModel,
  close: () -> Unit,
  onOpenBoard: (String) -> Unit,
  open: (RackDialog) -> Unit,
): PieceActions {
  fun closeFor(dialog: RackDialog): () -> Unit = {
    close()
    open(dialog)
  }
  return PieceActions(
    onEdit = closeFor(RackDialog.Edit(row.piece)),
    onCut = {
      val held = viewModel.cutToRecord(row.piece.id)
      closeFor(held?.let(RackDialog::Record) ?: RackDialog.Cut(row.piece))()
    },
    onRemove = closeFor(RackDialog.Remove(row.piece)),
    onRestore = { viewModel.update { it.restore(row.piece.id) } },
    onKeepAnyway = { kept -> viewModel.update { it.keepAnyway(row.piece.id, kept) } },
    onLeftoversChecked = { viewModel.update { it.leftoversChecked(row.piece.id) } },
    onOpenBoard = onOpenBoard,
    onRelease = { viewModel.update { it.loseClaims(row.piece.id, LostReason.RELEASED) } },
  )
}

/** The open [dialog], closed once what it is about has changed. */
@Composable
internal fun RackDialogs(
  dialog: RackDialog,
  state: RackUiState.Ready,
  viewModel: RackViewModel,
  onDialog: (RackDialog?) -> Unit,
) {
  if (!dialog.fits(state.rack)) {
    LaunchedEffect(dialog) { onDialog(null) }
    return
  }
  val changes =
    remember(viewModel) {
      RackChanges(viewModel::update, viewModel::now, viewModel::newPieceId)
    }
  when (dialog) {
    is RackDialog.Add ->
      PieceDialog(state, PieceDialogMode.Add(dialog.draft), changes, onDismiss = { onDialog(null) })
    is RackDialog.Edit ->
      PieceDialog(
        state,
        PieceDialogMode.Edit(dialog.piece),
        changes,
        onDismiss = { onDialog(null) },
      )
    RackDialog.Check ->
      CheckPieceDialog(
        state,
        onAddToRack = { onDialog(RackDialog.Add(it)) },
        onDismiss = { onDialog(null) },
      )
    is RackDialog.Cut -> CutDialog(dialog.piece, changes, onDismiss = { onDialog(null) })
    is RackDialog.Record ->
      RecordCutsDialog(
        dialog.cut,
        state.rack,
        onRecord = { viewModel.record(dialog.cut, it) },
        onDismiss = { onDialog(null) },
      )
    is RackDialog.Remove ->
      RemoveDialog(
        dialog.piece,
        state.uses[dialog.piece.id],
        changes,
        onDismiss = { onDialog(null) },
      )
    RackDialog.Review -> ReviewDialog(state.review, changes, onDismiss = { onDialog(null) })
  }
}
