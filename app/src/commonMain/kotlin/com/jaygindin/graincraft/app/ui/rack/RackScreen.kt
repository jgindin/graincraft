package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.components.LengthField
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.stock.RackSettings
import com.jaygindin.graincraft.core.stock.StockPiece
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_add
import graincraft.app.generated.resources.ic_search
import org.jetbrains.compose.resources.painterResource

/** The lumber rack: every piece the owner has, what each is good for, and the totals. */
@Composable
fun RackScreen(viewModel: RackViewModel) {
  val state by viewModel.state.collectAsState()
  var selected by remember { mutableStateOf<String?>(null) }
  var dialog by remember { mutableStateOf<RackDialog?>(null) }
  val ready = state as? RackUiState.Ready
  RackScaffold(
    actions = {
      if (ready != null) {
        ReviewButton(ready.reviewCount) { dialog = RackDialog.Review }
        RackActions(onCheck = { dialog = RackDialog.Check }, onAdd = { dialog = RackDialog.Add() })
      }
    },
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
      is RackUiState.Ready ->
        ReadyRack(s, viewModel, onSelect = { selected = it }, onDialog = { dialog = it })
    }
  }
  if (ready != null) {
    ready.rows
      .firstOrNull { it.piece.id == selected }
      ?.let { row ->
        PieceDetails(
          row,
          ready.rack,
          detailActions(row, viewModel, { selected = null }, { dialog = it }),
          onDismiss = { selected = null },
        )
      }
    dialog?.let { RackDialogs(it, ready, viewModel, onDialog = { next -> dialog = next }) }
  }
}

/** The dialog the Rack screen has open. */
private sealed interface RackDialog {
  data class Add(val draft: PieceDraft = PieceDraft()) : RackDialog

  data class Edit(val piece: StockPiece) : RackDialog

  data object Check : RackDialog

  data class Cut(val piece: StockPiece) : RackDialog

  data class Remove(val piece: StockPiece) : RackDialog

  data object Review : RackDialog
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

@Composable
private fun ReviewButton(count: Int, onClick: () -> Unit) {
  TextButton(
    onClick = onClick,
    enabled = count > 0,
    modifier = Modifier.padding(end = Spacing.sm).testTag("rack-review"),
  ) {
    Text("Review ($count)")
  }
}

@Composable
private fun RackActions(onCheck: () -> Unit, onAdd: () -> Unit, tag: String = "rack") {
  Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    OutlinedButton(onClick = onCheck, modifier = Modifier.testTag("$tag-check")) {
      Text("Check a piece")
    }
    Button(onClick = onAdd, modifier = Modifier.testTag("$tag-add")) {
      Icon(painterResource(Res.drawable.ic_add), contentDescription = null)
      Text("Add", modifier = Modifier.padding(start = Spacing.sm))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class) // TopAppBar is still experimental in Material 3
@Composable
private fun RackScaffold(
  actions: @Composable () -> Unit,
  content: @Composable ColumnScope.() -> Unit,
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Rack") },
        actions = {
          actions()
          Spacer(Modifier.width(Spacing.lg))
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
          ),
      )
    },
    containerColor = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxSize().testTag("screen-rack"),
  ) { padding ->
    Column(
      verticalArrangement = Arrangement.spacedBy(Spacing.md),
      modifier = Modifier.padding(padding).padding(horizontal = Spacing.xl),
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
  onDialog: (RackDialog) -> Unit,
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
    RackActions(
      onCheck = { onDialog(RackDialog.Check) },
      onAdd = { onDialog(RackDialog.Add()) },
      tag = "rack-empty",
    )
  } else {
    SearchBar(s, viewModel)
    LazyColumn(
      verticalArrangement = Arrangement.spacedBy(Spacing.xs),
      modifier = Modifier.weight(1f).fillMaxWidth().testTag("rack-list"),
    ) {
      items(s.rows, key = { it.piece.id }) { row -> PieceRow(row) { onSelect(row.piece.id) } }
    }
    Totals(s.totals, s.woodsInRack)
  }
  RackSettingsFields(s.settings, viewModel::setSettings)
}

@Composable
private fun SearchBar(s: RackUiState.Ready, viewModel: RackViewModel) {
  var query by remember { mutableStateOf("") }
  var woodId by remember { mutableStateOf<String?>(null) }
  var removed by remember { mutableStateOf(false) }
  Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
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
      modifier = Modifier.width(320.dp).testTag("rack-search"),
    )
    WoodFilter(s.woodsInRack, woodId) {
      woodId = it
      viewModel.filterWood(it)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
      Checkbox(
        checked = removed,
        onCheckedChange = {
          removed = it
          viewModel.showRemoved(it)
        },
        modifier = Modifier.testTag("rack-show-removed"),
      )
      Text("Show removed")
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class) // ExposedDropdownMenuBox is still experimental
@Composable
private fun WoodFilter(woods: List<WoodChoice>, selected: String?, onSelect: (String?) -> Unit) {
  var open by remember { mutableStateOf(false) }
  val options = listOf<WoodChoice?>(null) + woods
  fun name(w: WoodChoice?) = w?.name ?: "All"
  ExposedDropdownMenuBox(
    expanded = open,
    onExpandedChange = { open = it },
    modifier = Modifier.width(240.dp),
  ) {
    OutlinedTextField(
      value = name(woods.firstOrNull { it.id == selected }),
      onValueChange = {},
      readOnly = true,
      label = { Text("Wood") },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
      modifier =
        Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
          .fillMaxWidth()
          .testTag("rack-wood-filter"),
    )
    ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      options.forEach { option ->
        DropdownMenuItem(
          text = { Text(name(option)) },
          onClick = {
            onSelect(option?.id)
            open = false
          },
          modifier = Modifier.testTag("rack-wood-filter-${option?.id ?: "all"}"),
        )
      }
    }
  }
}

@Composable
private fun RackSettingsFields(settings: RackSettings, onChange: (RackSettings) -> Unit) {
  Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
    LengthField(
      "Rough edge allowance",
      settings.roughEdgeAllowance,
      { onChange(settings.copy(roughEdgeAllowance = it)) },
      modifier = Modifier.width(320.dp),
      testTag = "rack-rough-allowance",
      supportingText = "Taken off a rough board's width for its uneven edges.",
    )
    LengthField(
      "Shortest piece worth keeping",
      settings.shortestWorthKeeping,
      { onChange(settings.copy(shortestWorthKeeping = it)) },
      modifier = Modifier.width(320.dp),
      testTag = "rack-shortest-keep",
      supportingText = "Usable pieces shorter than this are listed as short.",
      allowZero = false,
    )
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
