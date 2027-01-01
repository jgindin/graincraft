package com.gindin.graincraft.app.ui.rack

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece

/** The dialog the Lumber screen has open. */
internal sealed interface RackDialog {
  data class Add(val draft: PieceDraft = PieceDraft()) : RackDialog

  data class Edit(val piece: StockPiece) : RackDialog

  data object Check : RackDialog

  data class Cut(val piece: StockPiece) : RackDialog

  data class Remove(val piece: StockPiece) : RackDialog

  data object Review : RackDialog
}

/** False once a sync has removed the piece the dialog is about, or changed the size being cut. */
private fun RackDialog.fits(rack: Rack): Boolean {
  val piece =
    when (this) {
      is RackDialog.Edit -> piece
      is RackDialog.Cut -> piece
      is RackDialog.Remove -> piece
      else -> return true
    }
  val now = rack.pieces.firstOrNull { it.id == piece.id }
  return now?.removed == null && (this !is RackDialog.Cut || now?.size == piece.size)
}

/** A piece's details close for the dialog they open, and stay open to restore or keep anyway. */
internal fun detailActions(
  row: RackRow,
  viewModel: RackViewModel,
  close: () -> Unit,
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
    is RackDialog.Remove -> RemoveDialog(dialog.piece, changes, onDismiss = { onDialog(null) })
    RackDialog.Review -> ReviewDialog(state.review, changes, onDismiss = { onDialog(null) })
  }
}

/**
 * One piece's details over whatever screen is behind them, with the dialogs they open, as the
 * Lumber screen shows them.
 *
 * @param onClose once the details, or a dialog opened from them, are closed, and when the piece is
 *   no longer in the rack.
 */
@Composable
private fun PieceDetailsOver(pieceId: String, viewModel: RackViewModel, onClose: () -> Unit) {
  val state by viewModel.state.collectAsState()
  var dialog by remember { mutableStateOf<RackDialog?>(null) }
  val ready = state as? RackUiState.Ready
  val row = ready?.rows?.firstOrNull { it.piece.id == pieceId }
  val open = dialog
  when {
    state is RackUiState.Loading -> {}
    ready == null || row == null -> LaunchedEffect(Unit) { onClose() }
    open != null ->
      RackDialogs(open, ready, viewModel) { if (it == null) onClose() else dialog = it }
    else -> {
      val actions = detailActions(row, viewModel, close = {}) { dialog = it }
      PieceDetails(row, ready.rack, actions, onDismiss = onClose)
    }
  }
}

/**
 * Shows a piece's details over this screen when what it returns is called with the piece's id.
 *
 * @param newRack makes the view model they work on, once any are opened.
 */
@Composable
internal fun rememberPieceDetails(newRack: () -> RackViewModel): (String) -> Unit {
  var shown by rememberSaveable { mutableStateOf<String?>(null) }
  shown?.let { PieceDetailsOver(it, viewModel { newRack() }) { shown = null } }
  return { shown = it }
}
