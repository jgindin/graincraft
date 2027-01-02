package com.gindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.AppAction
import com.gindin.graincraft.app.ui.lumber.BoardLumber
import com.gindin.graincraft.app.ui.lumber.LumberOfBoard
import com.gindin.graincraft.app.ui.lumber.OpenPieces
import com.gindin.graincraft.app.ui.lumber.StartBoardDialog
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.compile.message
import com.gindin.graincraft.core.design.kind
import com.gindin.graincraft.core.fabrication.CompileError
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_arrow_back
import graincraft.app.generated.resources.ic_print
import graincraft.app.generated.resources.ic_redo
import graincraft.app.generated.resources.ic_undo
import org.jetbrains.compose.resources.painterResource

private val THREE_PANES_FROM = 1200.dp
private val DESIGN_PANE_WIDTH = 360.dp
internal val RESULTS_PANE_WIDTH = 380.dp
private val NAME_FIELD_WIDTH = 320.dp

/**
 * The design editor: the design's parameters on the left, the board in the centre, and its issues,
 * build guide and lumber on the right. Below 1200 dp of window width the right pane becomes tabs
 * beside the preview.
 *
 * @param lumber how the board comes from the owner's lumber.
 * @param packetWaiting whether an export is waiting for the board to be planned.
 * @param snackbars where the shop packet export reports that it saved the file.
 * @param paintKeys registers the painting shortcuts while the paint canvas has focus.
 * @param board starts the board and what follows, or null to only look at its lumber.
 */
@Composable
fun EditorScreen(
  viewModel: EditorViewModel,
  lumber: LumberOfBoard?,
  onBack: () -> Unit,
  onExport: () -> Unit,
  packetWaiting: Boolean = false,
  snackbars: SnackbarHostState = remember { SnackbarHostState() },
  paintKeys: @Composable (Map<AppAction, () -> Unit>) -> Unit = {},
  board: BoardLumber? = null,
) {
  val state by viewModel.state.collectAsState()
  val focus = LocalFocusManager.current
  val compiled = rememberLastCompiled(state.compile)
  val errors = (state.compile as? CompileResult.Failed)?.errors.orEmpty()
  val tab = rememberSaveable { mutableStateOf(EditorTab.PREVIEW) }
  // Kept here, not in the results, which leave the composition while a narrow window shows the
  // preview and when the window's width changes the layout.
  val openIds = rememberSaveable { mutableStateOf(emptySet<String>()) }
  val openPieces = remember(openIds) { OpenPieces(openIds) }
  val centre =
    CentreState(rememberSaveable { mutableStateOf(CentreMode.PREVIEW) }, viewModel, paintKeys)

  Scaffold(
    topBar = {
      EditorTopBar(
        state = state,
        onBack = onBack,
        onRename = { name -> viewModel.edit("name") { it.copy(name = name) } },
        // A field being typed in would otherwise keep showing its text over the restored value.
        onUndo = {
          focus.clearFocus()
          viewModel.undo()
        },
        onRedo = {
          focus.clearFocus()
          viewModel.redo()
        },
        onFinish = viewModel::setFinish,
        onExport = onExport,
        canExport = state.compile is CompileResult.Ok,
        packetWaiting = packetWaiting,
      )
    },
    snackbarHost = { PacketSnackbarHost(snackbars) },
    containerColor = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxSize().testTag("screen-editor"),
  ) { padding ->
    EditorPanes(
      state,
      viewModel,
      compiled,
      errors,
      lumber,
      openPieces,
      board,
      centre,
      tab,
      Modifier.padding(padding),
    )
  }

  board?.let { StartBoardDialog(it, state.woods) }
  state.pendingGrainSwitch?.let { mode ->
    GrainSwitchDialog(
      mode,
      state.design.pattern.kind.grainSwitchMessage(mode),
      onConfirm = { viewModel.confirmGrainSwitch(mode) },
      onCancel = viewModel::cancelGrainSwitch,
    )
  }
}

/**
 * The design pane, the centre and the results: three panes from 1200 dp of window width, or the
 * design pane beside tabs that include the centre as Preview.
 */
@Composable
private fun EditorPanes(
  state: EditorState,
  viewModel: EditorViewModel,
  compiled: CompiledDesign?,
  errors: List<CompileError>,
  lumber: LumberOfBoard?,
  openPieces: OpenPieces,
  board: BoardLumber?,
  centre: CentreState,
  tab: MutableState<EditorTab>,
  modifier: Modifier,
) {
  val results: @Composable (EditorTab, Modifier) -> Unit = { shown, place ->
    ResultContent(
      shown,
      state.compile,
      state.woods,
      compiled,
      errors,
      lumber,
      openPieces,
      board,
      place,
    )
  }
  Box(modifier.fillMaxSize()) {
    // The window's width, not the editor's: the rail beside the editor does not count.
    val threePanes = windowWidth() >= THREE_PANES_FROM
    Row(Modifier.fillMaxSize()) {
      DesignPane(
        state,
        viewModel,
        errors,
        // There are none while the rack is loading or locked.
        pieces = lumber?.pieces.orEmpty(),
        onEditPicture = {
          centre.mode.value = CentreMode.PAINT
          tab.value = EditorTab.PREVIEW
        },
        Modifier.width(DESIGN_PANE_WIDTH).fillMaxHeight(),
      )
      VerticalDivider()
      if (threePanes) {
        Centre(state, compiled, errors, centre, Modifier.weight(1f).fillMaxHeight())
        VerticalDivider()
        Column(Modifier.width(RESULTS_PANE_WIDTH).fillMaxHeight()) {
          val shown = if (tab.value == EditorTab.PREVIEW) EditorTab.BUILD else tab.value
          ResultTabs(
            EditorTab.RESULTS,
            shown,
            issueSummary(state.compile, compiled, errors),
            onSelect = { tab.value = it },
          )
          results(shown, Modifier.weight(1f))
        }
      } else {
        Column(Modifier.weight(1f).fillMaxHeight()) {
          ResultTabs(
            EditorTab.entries,
            tab.value,
            issueSummary(state.compile, compiled, errors),
            onSelect = { tab.value = it },
          )
          if (tab.value == EditorTab.PREVIEW) {
            Centre(state, compiled, errors, centre, Modifier.weight(1f).fillMaxWidth())
          } else {
            results(tab.value, Modifier.weight(1f))
          }
        }
      }
    }
  }
}

@Composable
private fun PacketSnackbarHost(state: SnackbarHostState) {
  SnackbarHost(state) { data ->
    Snackbar(
      action = {
        data.visuals.actionLabel?.let { label ->
          TextButton(
            onClick = { data.performAction() },
            modifier = Modifier.testTag("snackbar-open-packet"),
          ) {
            Text(label)
          }
        }
      },
    ) {
      Text(data.visuals.message)
    }
  }
}

@Composable
private fun windowWidth(): Dp =
  with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }

/**
 * The latest successful compile. While the design has errors the preview keeps showing the last
 * board that worked, so one bad keystroke does not blank the screen.
 */
@Composable
private fun rememberLastCompiled(compile: CompileResult?): CompiledDesign? {
  val last = remember { mutableStateOf<CompiledDesign?>(null) }
  val now = (compile as? CompileResult.Ok)?.compiled
  SideEffect { if (now != null) last.value = now }
  return now ?: last.value
}

@OptIn(ExperimentalMaterial3Api::class) // TopAppBar and SegmentedButton are still experimental
@Composable
private fun EditorTopBar(
  state: EditorState,
  onBack: () -> Unit,
  onRename: (String) -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onFinish: (Finish) -> Unit,
  onExport: () -> Unit,
  canExport: Boolean,
  packetWaiting: Boolean,
) {
  TopAppBar(
    navigationIcon = {
      IconButton(onClick = onBack, modifier = Modifier.testTag("editor-back")) {
        Icon(painterResource(Res.drawable.ic_arrow_back), contentDescription = "Back")
      }
    },
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
      ) {
        NameField(state.design.name, onRename)
        SaveStatusText(state.saveStatus)
      }
    },
    actions = {
      IconButton(
        onClick = onUndo,
        enabled = state.canUndo,
        modifier = Modifier.testTag("editor-undo"),
      ) {
        Icon(painterResource(Res.drawable.ic_undo), contentDescription = "Undo")
      }
      IconButton(
        onClick = onRedo,
        enabled = state.canRedo,
        modifier = Modifier.testTag("editor-redo"),
      ) {
        Icon(painterResource(Res.drawable.ic_redo), contentDescription = "Redo")
      }
      FinishPicker(state.finish, onFinish, Modifier.padding(horizontal = Spacing.md))
      ExportButton(onExport, canExport, packetWaiting)
    },
    colors =
      TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
  )
}

@OptIn(ExperimentalMaterial3Api::class) // SegmentedButtonDefaults is still experimental
@Composable
private fun ExportButton(onExport: () -> Unit, canExport: Boolean, waiting: Boolean) {
  FilledTonalButton(
    onClick = onExport,
    enabled = canExport && !waiting,
    modifier = Modifier.padding(end = Spacing.md).testTag("editor-export"),
  ) {
    val size = Modifier.size(SegmentedButtonDefaults.IconSize)
    if (waiting) {
      CircularProgressIndicator(size.testTag("editor-export-waiting"))
    } else {
      Icon(painterResource(Res.drawable.ic_print), contentDescription = null, modifier = size)
    }
    Text("Export packet", Modifier.padding(start = Spacing.sm))
  }
}

/**
 * The design's name, renamed as it is typed so leaving the editor never loses it; a blank field
 * leaves the old name and shows it again when the field is left.
 */
@Composable
private fun NameField(name: String, onRename: (String) -> Unit) {
  val focus = LocalFocusManager.current
  var text by remember { mutableStateOf(name) }
  // A name changed from outside the field, such as by undo, replaces what it shows; the user's
  // own typing (spaces at the end included) is left alone.
  LaunchedEffect(name) { if (text.trim() != name) text = name }
  OutlinedTextField(
    value = text,
    onValueChange = {
      text = it
      val trimmed = it.trim()
      if (trimmed.isNotEmpty() && trimmed != name) onRename(trimmed)
    },
    singleLine = true,
    textStyle = MaterialTheme.typography.titleMedium,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    modifier =
      Modifier.width(NAME_FIELD_WIDTH).testTag("editor-name").onFocusChanged {
        if (!it.isFocused && text.isBlank()) text = name
      },
  )
}

@Composable
private fun SaveStatusText(status: SaveStatus) {
  val (text, colour) =
    when (status) {
      SaveStatus.SAVED -> "Saved" to MaterialTheme.colorScheme.onSurfaceVariant
      SaveStatus.SAVING -> "Saving…" to MaterialTheme.colorScheme.onSurfaceVariant
      SaveStatus.ERROR -> "Couldn't save; will retry" to MaterialTheme.colorScheme.error
    }
  Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = colour,
    modifier = Modifier.testTag("editor-save-status"),
  )
}

@OptIn(ExperimentalMaterial3Api::class) // SegmentedButton is still experimental in Material 3
@Composable
internal fun FinishPicker(finish: Finish, onPick: (Finish) -> Unit, modifier: Modifier) {
  SingleChoiceSegmentedButtonRow(modifier) {
    Finish.entries.forEachIndexed { i, f ->
      SegmentedButton(
        selected = finish == f,
        onClick = { onPick(f) },
        shape = SegmentedButtonDefaults.itemShape(i, Finish.entries.size),
        modifier = Modifier.testTag("editor-finish-${f.name.lowercase()}"),
      ) {
        Text(if (f == Finish.RAW) "Raw" else "Oiled")
      }
    }
  }
}
