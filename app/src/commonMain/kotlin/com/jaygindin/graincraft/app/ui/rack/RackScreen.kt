package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.components.VerticalScrollIndicator
import com.jaygindin.graincraft.app.ui.components.isNarrow
import com.jaygindin.graincraft.app.ui.components.screenMargin
import com.jaygindin.graincraft.app.ui.components.searchWidth
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.StockPiece
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_search
import org.jetbrains.compose.resources.painterResource

/**
 * The lumber rack: every piece the owner has, what each is good for, and the totals.
 *
 * @param detailsBeside shows a chosen piece beside the list, where otherwise it opens over it.
 */
@Composable
fun RackScreen(viewModel: RackViewModel, detailsBeside: Boolean = false) {
  val state by viewModel.state.collectAsState()
  var dialog by remember { mutableStateOf<RackDialog?>(null) }
  val ready = state as? RackUiState.Ready
  RackScaffold(
    actions = { if (ready != null) TitleBarActions(ready.reviewCount) { dialog = it } },
    floating = { if (isNarrow() && ready != null) AddFloating { dialog = RackDialog.Add() } },
  ) {
    when (val s = state) {
      RackUiState.Loading -> {}
      RackUiState.Newer ->
        Text(
          "Your rack was saved by a newer version of GrainCraft Studio. Update the app to see " +
            "and change it.",
          modifier = Modifier.testTag("rack-newer"),
        )
      is RackUiState.Unreadable -> UnreadableRack(s.fileName, viewModel::startNewRack)
      is RackUiState.Ready -> RackAndPiece(s, viewModel, detailsBeside) { dialog = it }
    }
  }
  if (ready != null) {
    dialog?.let {
      if (it.fits(ready.rack)) RackDialogs(it, ready, viewModel) { next -> dialog = next }
      else LaunchedEffect(it) { dialog = null }
    }
  }
}

@Composable
private fun TitleBarActions(reviewCount: Int, onDialog: (RackDialog) -> Unit) {
  ReviewButton(reviewCount) { onDialog(RackDialog.Review) }
  if (isNarrow()) {
    CheckButton { onDialog(RackDialog.Check) }
  } else {
    RackActions(
      onCheck = { onDialog(RackDialog.Check) },
      onAdd = { onDialog(RackDialog.Add()) },
    )
  }
}

/** The list, and the piece chosen in it: beside the list when [beside], otherwise over it. */
@Composable
private fun RackAndPiece(
  s: RackUiState.Ready,
  viewModel: RackViewModel,
  beside: Boolean,
  onDialog: (RackDialog) -> Unit,
) {
  var selected by remember { mutableStateOf<String?>(null) }
  val row = s.rows.firstOrNull { it.piece.id == selected }
  val close = { selected = null }
  val actions = row?.let { detailActions(it, viewModel, if (beside) ({}) else close, onDialog) }
  Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
    Column(
      verticalArrangement = Arrangement.spacedBy(Spacing.md),
      modifier = Modifier.weight(1f),
    ) {
      ReadyRack(s, viewModel, onSelect = { selected = it })
    }
    if (beside && s.rack.pieces.isNotEmpty()) {
      val pane = Modifier.width(PANE_WIDTH).fillMaxHeight().padding(bottom = Spacing.lg)
      PiecePane(row, s.rack, actions, pane)
    }
  }
  if (!beside && row != null && actions != null) {
    PieceDetails(row, s.rack, actions, onDismiss = close)
  }
}

// What Material gives the pane beside a list.
private val PANE_WIDTH = 360.dp

/** The dialog the Rack screen has open. */
private sealed interface RackDialog {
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
private fun detailActions(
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

@Composable
private fun RackDialogs(
  dialog: RackDialog,
  state: RackUiState.Ready,
  viewModel: RackViewModel,
  onDialog: (RackDialog?) -> Unit,
) {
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

@OptIn(ExperimentalMaterial3Api::class) // TopAppBar is still experimental in Material 3
@Composable
private fun RackScaffold(
  actions: @Composable () -> Unit,
  floating: @Composable () -> Unit,
  content: @Composable ColumnScope.() -> Unit,
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Lumber Rack", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        actions = {
          actions()
          Spacer(Modifier.width(if (isNarrow()) Spacing.xs else Spacing.lg))
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
          ),
      )
    },
    floatingActionButton = floating,
    containerColor = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxSize().testTag("screen-rack"),
  ) { padding ->
    Column(
      verticalArrangement = Arrangement.spacedBy(Spacing.md),
      modifier = Modifier.padding(padding).padding(horizontal = screenMargin()),
    ) {
      content()
    }
  }
}

@Composable
private fun ColumnScope.ReadyRack(
  s: RackUiState.Ready,
  viewModel: RackViewModel,
  onSelect: (String) -> Unit,
) {
  s.keptFile?.let {
    Text(
      "The unreadable rack file is kept as $it.",
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.testTag("rack-kept-file"),
    )
  }
  if (s.rack.pieces.isEmpty()) {
    Text(
      "Your rack lists the lumber you have, offcuts included, so you can see what each piece " +
        "is good for before you buy more.",
      modifier = Modifier.testTag("rack-empty"),
    )
  } else {
    SearchBar(viewModel)
    var open by remember { mutableStateOf(emptySet<String>()) }
    val listState = rememberLazyListState()
    Box(Modifier.weight(1f).fillMaxWidth()) {
      LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        // The last piece can be scrolled clear of the floating Add button.
        contentPadding = PaddingValues(bottom = if (isNarrow()) Spacing.xl * 2 else 0.dp),
        modifier = Modifier.fillMaxSize().padding(end = Spacing.md).testTag("rack-list"),
      ) {
        s.groups.forEach { group ->
          val isOpen = s.searching || group.woodId in open
          item(key = "wood-${group.woodId}") {
            WoodRow(group, isOpen) {
              open = if (group.woodId in open) open - group.woodId else open + group.woodId
            }
          }
          if (isOpen) {
            items(group.rows, key = { it.piece.id }) { row ->
              PieceRow(
                row,
                onRelabelDone = { viewModel.update { it.relabelDone(row.piece.id) } },
                onClick = { onSelect(row.piece.id) },
              )
            }
          }
        }
      }
      VerticalScrollIndicator(
        listState,
        Modifier.align(Alignment.CenterEnd).fillMaxHeight().testTag("rack-list-scrollbar"),
      )
    }
    Totals(s.totals)
  }
}

@Composable
private fun SearchBar(viewModel: RackViewModel) {
  var query by remember { mutableStateOf("") }
  var removed by remember { mutableStateOf(false) }
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = {
        query = it
        viewModel.search(it)
      },
      placeholder = { Text("Search label, wood, location…") },
      leadingIcon = { Icon(painterResource(Res.drawable.ic_search), contentDescription = null) },
      singleLine = true,
      modifier = Modifier.then(searchWidth()).testTag("rack-search"),
    )
    // The whole row toggles, label included, as Material's checkbox guidance has it.
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier.toggleable(value = removed, role = Role.Checkbox) {
            removed = it
            viewModel.showRemoved(it)
          }
          .testTag("rack-show-removed"),
    ) {
      Checkbox(checked = removed, onCheckedChange = null)
      Text("Show removed", modifier = Modifier.padding(start = Spacing.sm))
    }
  }
}

@Composable
private fun UnreadableRack(fileName: String, onStartNew: () -> Unit) {
  var confirming by remember { mutableStateOf(false) }
  Text(
    "Your rack file, $fileName, can't be read. It is left as it is, so nothing in it is lost, " +
      "and the rack stays locked until you start a new one.",
    modifier = Modifier.testTag("rack-unreadable"),
  )
  Button(onClick = { confirming = true }, modifier = Modifier.testTag("rack-start-new")) {
    Text("Start a new rack")
  }
  if (confirming) {
    AlertDialog(
      onDismissRequest = { confirming = false },
      title = { Text("Start a new rack?") },
      text = {
        Text(
          "Labels in the new rack start again and may repeat labels already pencilled on your " +
            "boards. $fileName is kept beside it, renamed rack.unreadable-‹time›.json, so it " +
            "can be repaired by hand.",
          modifier = Modifier.testTag("rack-start-new-text"),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            confirming = false
            onStartNew()
          },
          modifier = Modifier.testTag("rack-start-new-confirm"),
        ) {
          Text("Start a new rack")
        }
      },
      dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
    )
  }
}
