package com.gindin.graincraft.app.viewer

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.gindin.graincraft.app.ui.library.LibraryContent
import com.gindin.graincraft.app.ui.library.LibraryLumber
import com.gindin.graincraft.app.ui.library.LibraryViewModel
import kotlinx.coroutines.launch

/** The designs to choose from. A file can be imported; nothing here changes a design. */
@Composable
internal fun DesignsScreen(viewModel: LibraryViewModel, onOpen: (String) -> Unit) {
  val state by viewModel.state.collectAsState()
  val lumber by viewModel.lumber.collectAsState()
  val snackbars = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  LaunchedEffect(state.message) {
    val text = state.message ?: return@LaunchedEffect
    snackbars.showSnackbar(text)
    viewModel.clearMessage()
  }
  LibraryContent(
    state = state,
    lumber = LibraryLumber(lumber, filter = null),
    snackbars = snackbars,
    onImport = { scope.launch { viewModel.importFile() } },
    onOpen = onOpen,
    edits = null,
  )
}
