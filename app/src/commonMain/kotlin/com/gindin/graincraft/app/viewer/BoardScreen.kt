package com.gindin.graincraft.app.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.gindin.graincraft.app.ui.editor.CompileErrorCard
import com.gindin.graincraft.app.ui.editor.DimensionsChip
import com.gindin.graincraft.app.ui.editor.EditorTab
import com.gindin.graincraft.app.ui.editor.Finish
import com.gindin.graincraft.app.ui.editor.FinishPicker
import com.gindin.graincraft.app.ui.editor.ResultContent
import com.gindin.graincraft.app.ui.editor.ResultTabs
import com.gindin.graincraft.app.ui.editor.issueSummary
import com.gindin.graincraft.app.ui.lumber.BoardLumber
import com.gindin.graincraft.app.ui.lumber.LumberOfBoard
import com.gindin.graincraft.app.ui.lumber.OpenPieces
import com.gindin.graincraft.app.ui.lumber.StartBoardDialog
import com.gindin.graincraft.app.ui.preview.BoardPreview
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.wood.Woods
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_arrow_back
import graincraft.app.generated.resources.ic_print
import org.jetbrains.compose.resources.painterResource

/**
 * One board to look at: its preview, build guide, lumber and issues in tabs, and a button that
 * prints its shop packet. Nothing here changes the design.
 *
 * @param lumber how the board comes from the owner's lumber.
 * @param snackbars where a message such as a failed print shows.
 * @param packetWaiting whether a print is waiting for the board to be planned.
 * @param actions starts the board and what follows, or null to only look at its lumber.
 * @param onBack leaves the board, or null when the list of designs shows beside it.
 */
@Composable
fun BoardScreen(
  viewModel: BoardViewModel,
  lumber: LumberOfBoard?,
  onBack: (() -> Unit)?,
  onPrint: () -> Unit,
  packetWaiting: Boolean = false,
  snackbars: SnackbarHostState = remember { SnackbarHostState() },
  actions: BoardLumber? = null,
) {
  val state by viewModel.state.collectAsState()
  val ready = state as? BoardUiState.Ready
  Scaffold(
    topBar = {
      BoardTopBar(
        name = ready?.design?.name.orEmpty(),
        onBack = onBack,
        onPrint = onPrint,
        canPrint = ready?.compile is CompileResult.Ok,
        packetWaiting = packetWaiting,
      )
    },
    snackbarHost = { SnackbarHost(snackbars) },
    containerColor = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxSize().testTag("screen-board"),
  ) { padding ->
    Box(Modifier.padding(padding).fillMaxSize()) {
      when (state) {
        BoardUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
        BoardUiState.Gone -> Unit
        is BoardUiState.Ready ->
          ready?.let { BoardTabs(it, lumber, actions, besideTheList = onBack == null) }
      }
    }
  }
  if (ready != null && actions != null) StartBoardDialog(actions, ready.woods)
}

@OptIn(ExperimentalMaterial3Api::class) // TopAppBar is still experimental in Material 3
@Composable
private fun BoardTopBar(
  name: String,
  onBack: (() -> Unit)?,
  onPrint: () -> Unit,
  canPrint: Boolean,
  packetWaiting: Boolean,
) {
  TopAppBar(
    navigationIcon = {
      if (onBack != null) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("board-back")) {
          Icon(painterResource(Res.drawable.ic_arrow_back), contentDescription = "Back")
        }
      }
    },
    title = {
      Text(
        name,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("board-name"),
      )
    },
    actions = {
      IconButton(
        onClick = onPrint,
        enabled = canPrint && !packetWaiting,
        // The spinner has semantics of its own, which don't give the button a name.
        modifier =
          Modifier.testTag("board-print").semantics {
            if (packetWaiting) contentDescription = "Print"
          },
      ) {
        if (packetWaiting) {
          CircularProgressIndicator(Modifier.size(Spacing.xl).testTag("board-print-waiting"))
        } else {
          Icon(painterResource(Res.drawable.ic_print), contentDescription = "Print")
        }
      }
    },
    colors =
      TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
  )
}

@Composable
private fun BoardTabs(
  board: BoardUiState.Ready,
  lumber: LumberOfBoard?,
  actions: BoardLumber?,
  besideTheList: Boolean,
) {
  var tab by rememberSaveable { mutableStateOf(EditorTab.PREVIEW) }
  // Kept here, not in the tabs they belong to, which leave the composition while another shows.
  val finish = rememberSaveable { mutableStateOf(Finish.RAW) }
  val showDimensions = rememberSaveable { mutableStateOf(true) }
  val openIds = rememberSaveable { mutableStateOf(emptySet<String>()) }
  val openPieces = remember(openIds) { OpenPieces(openIds) }
  val compiled = (board.compile as? CompileResult.Ok)?.compiled
  val errors = (board.compile as? CompileResult.Failed)?.errors.orEmpty()
  Column(Modifier.fillMaxSize()) {
    // Turning the device moves this screen between two layouts, and Compose crashes measuring the
    // Issues badge if the tabs it already laid out move along. The key gives each layout new ones.
    key(besideTheList) {
      ResultTabs(
        EditorTab.entries,
        tab,
        issueSummary(board.compile, compiled, errors),
        onSelect = { tab = it },
      )
    }
    if (tab == EditorTab.PREVIEW) {
      if (errors.isNotEmpty()) {
        CompileErrorCard(errors, Modifier.fillMaxWidth().padding(Spacing.lg))
      }
      if (compiled != null) {
        BoardPreviewTab(compiled, board.woods, finish, showDimensions, Modifier.weight(1f))
      }
    } else {
      ResultContent(
        tab,
        board.compile,
        board.woods,
        compiled,
        errors,
        lumber,
        openPieces,
        actions,
        Modifier.weight(1f),
      )
    }
  }
}

/**
 * The board under a row with its finish and Dimensions chip, which a narrow or short pane has no
 * room for on top of the board.
 */
@Composable
private fun BoardPreviewTab(
  compiled: CompiledDesign,
  woods: Woods,
  finishState: MutableState<Finish>,
  dimensionsState: MutableState<Boolean>,
  modifier: Modifier,
) {
  var finish by finishState
  var showDimensions by dimensionsState
  Column(modifier.fillMaxWidth()) {
    Row(
      Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FinishPicker(finish, onPick = { finish = it }, Modifier)
      DimensionsChip(showDimensions, onToggle = { showDimensions = !showDimensions }, Modifier)
    }
    BoardPreview(
      layout = compiled.layout,
      woods = woods,
      finish = finish,
      edges = compiled.design.edges,
      target = compiled.design.finished,
      showDimensions = showDimensions,
      modifier = Modifier.weight(1f).fillMaxWidth(),
    )
  }
}
