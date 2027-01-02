package com.gindin.graincraft.app.ui.rack

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.leftoversChecked
import com.gindin.graincraft.core.stock.loseClaims

/** The dialog the Lumber screen has open. */
internal sealed interface RackDialog {
  data class Add(val draft: PieceDraft = PieceDraft()) : RackDialog

  data class Edit(val piece: StockPiece) : RackDialog

  data object Check : RackDialog

  data class Cut(val piece: StockPiece) : RackDialog

  data class Remove(val piece: StockPiece) : RackDialog

  data object Review : RackDialog
}

/**
 * False once a sync has removed the piece the dialog is about, or changed the size being cut or
 * given the piece to a board.
 */
private fun RackDialog.fits(rack: Rack): Boolean {
  val piece =
    when (this) {
      is RackDialog.Edit -> piece
      is RackDialog.Cut -> piece
      is RackDialog.Remove -> piece
      else -> return true
    }
  val now = rack.pieces.firstOrNull { it.id == piece.id }
  val canCut = now?.size == piece.size && piece.id !in rack.claims()
  return now?.removed == null && (this !is RackDialog.Cut || canCut)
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
    onCut = closeFor(RackDialog.Cut(row.piece)),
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
