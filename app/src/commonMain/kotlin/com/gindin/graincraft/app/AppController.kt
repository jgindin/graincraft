package com.gindin.graincraft.app

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.app.data.WindowPlacement
import com.gindin.graincraft.app.ui.editor.EditorScreen
import com.gindin.graincraft.app.ui.editor.EditorViewModel
import com.gindin.graincraft.app.ui.editor.rememberPacketExport
import com.gindin.graincraft.app.ui.library.LibraryViewModel
import com.gindin.graincraft.app.ui.library.alsoPlannedBy
import com.gindin.graincraft.app.ui.lumber.BoardLumber
import com.gindin.graincraft.app.ui.rack.RackViewModel
import com.gindin.graincraft.app.ui.rack.rememberPieceDetails
import com.gindin.graincraft.app.ui.settings.SettingsViewModel
import com.gindin.graincraft.app.ui.shop.ShopViewModel
import com.gindin.graincraft.app.ui.woods.WoodsViewModel
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.design.BoardDesign
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/** How long closing the window waits for each write before it exits anyway. */
const val CLOSE_TIMEOUT_MILLIS = 5_000L

/**
 * What a keyboard shortcut asks the app to do. The painting ones (a tool, or palette entry 1 to 8)
 * are plain keys, which the paint canvas handles only while it has focus.
 */
enum class AppAction {
  NEW_DESIGN,
  UNDO,
  REDO,
  EXPORT_PACKET,
  FIND_WOOD,
  BACK,
  FORWARD,
  BRUSH,
  FILL,
  PICK,
  SPECIES_1,
  SPECIES_2,
  SPECIES_3,
  SPECIES_4,
  SPECIES_5,
  SPECIES_6,
  SPECIES_7,
  SPECIES_8;

  companion object {
    /** Choosing palette entries 1 to 8, in order. */
    val SPECIES =
      listOf(SPECIES_1, SPECIES_2, SPECIES_3, SPECIES_4, SPECIES_5, SPECIES_6, SPECIES_7, SPECIES_8)
  }
}

/**
 * What the window needs from the running app: its shortcuts, and the writes to finish before it
 * closes. The screens on show register what each shortcut does there.
 */
class AppController {
  internal var openEditor: EditorViewModel? = null

  /** The settings the Settings screen edits; the window placement is written through them too. */
  internal var settings: SettingsViewModel? = null

  /** The shop profile the Shop screen edits, whose last change is written before closing. */
  internal var shop: ShopViewModel? = null

  /**
   * Takes the focus from the field being typed in, which commits it: a length is only in the design
   * or the shop profile once its field is left.
   */
  internal var commitTyping: () -> Unit = {}

  private val lastWrites = mutableListOf<suspend () -> Unit>()

  /** How many writes [prepareToClose] finishes besides the open design's and the settings'. */
  internal val finishing: Int
    get() = lastWrites.size

  /** Finishes [write] before the window closes. It is for what lives as long as the window. */
  internal fun finishBeforeClosing(write: suspend () -> Unit) {
    lastWrites += write
  }

  // Later registrations win, so the editor's undo is used while it is open.
  private val handlers = mutableListOf<Map<AppAction, () -> Unit>>()

  /** Does [action] if a screen on show handles it; false leaves the key to whatever has focus. */
  fun perform(action: AppAction): Boolean {
    val handler = handlers.lastOrNull { action in it }?.getValue(action) ?: return false
    handler()
    return true
  }

  /** Makes [actions] available until the returned function is called. */
  internal fun register(actions: Map<AppAction, () -> Unit>): () -> Unit {
    handlers += actions
    return { handlers.removeAll { it === actions } }
  }

  /**
   * Writes any pending change of the open design, with the length still being typed; does nothing
   * when none is open.
   */
  suspend fun flushOpenEditor() {
    if (openEditor == null) return
    commitTyping()
    openEditor?.flush()
  }

  /**
   * Writes the open design, the shop profile, what [finishBeforeClosing] was given and then
   * [placement] before the window closes. Each write gets [CLOSE_TIMEOUT_MILLIS], so a disk that
   * has stopped answering cannot keep the app open forever. One that fails is left out: the others
   * are still written, and the window closes.
   */
  suspend fun prepareToClose(placement: WindowPlacement?) {
    commitTyping()
    // The writes run apart from the caller, since a write that has started cannot be cancelled
    // and the caller must be able to stop waiting for it.
    val detached = CoroutineScope(currentCoroutineContext().minusKey(Job))
    awaitAtMost(detached.async { attempt { flushOpenEditor() } })
    awaitAtMost(detached.async { attempt { shop?.flush() ?: Unit } })
    for (write in lastWrites.toList()) awaitAtMost(detached.async { attempt(write) })
    val settings = settings
    if (placement != null && settings != null) {
      awaitAtMost(detached.async { attempt { settings.saveWindow(placement) } })
    }
  }

  // A failure must not reach the scope the writes share, since it would cancel the next writes.
  // Store failures are platform exceptions that common code cannot name.
  @Suppress("TooGenericExceptionCaught", "SwallowedException")
  private suspend fun attempt(write: suspend () -> Unit) {
    try {
      write()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      // The window is closing, so there is nowhere left to say so.
    }
  }

  private suspend fun awaitAtMost(write: Deferred<Unit>) {
    withTimeoutOrNull(CLOSE_TIMEOUT_MILLIS) { write.await() }
  }
}

/**
 * Gives [controller] the app's [settings] while this is in the composition: closing the window
 * writes its placement through them, so that write never races a change made in Settings.
 */
@Composable
internal fun RegisterSettings(controller: AppController, settings: SettingsViewModel) {
  DisposableEffect(controller, settings) {
    controller.settings = settings
    onDispose { if (controller.settings === settings) controller.settings = null }
  }
}

/**
 * Gives [controller] the app's [shop] profile and the way to commit the field being typed in, while
 * this is in the composition.
 */
@Composable
internal fun RegisterTyping(controller: AppController, shop: ShopViewModel) {
  val focus = LocalFocusManager.current
  DisposableEffect(controller, shop, focus) {
    val commit = { focus.clearFocus() }
    controller.shop = shop
    controller.commitTyping = commit
    onDispose {
      if (controller.shop === shop) controller.shop = null
      if (controller.commitTyping === commit) controller.commitTyping = {}
    }
  }
}

/** Registers [actions] with [controller] while this is in the composition. */
@Composable
internal fun RegisterActions(controller: AppController, actions: Map<AppAction, () -> Unit>) {
  val current by rememberUpdatedState(actions)
  DisposableEffect(controller) {
    val stable = current.keys.associateWith { key -> { current[key]?.invoke() ?: Unit } }
    val unregister = controller.register(stable)
    onDispose { unregister() }
  }
}

/** The app's custom woods, whose last change [controller] writes before closing. */
@Composable
internal fun keptWoods(graph: AppGraph, controller: AppController): WoodsViewModel = viewModel {
  WoodsViewModel(graph.store).also { controller.finishBeforeClosing(it::flush) }
}

/** The app's lumber rack, whose last change [controller] writes before closing. */
@Composable
internal fun keptRack(graph: AppGraph, controller: AppController): SharedRack = viewModel {
  SharedRack(graph.store, graph.clock, graph.newId).also {
    controller.finishBeforeClosing(it::flush)
  }
}

/** The plan of [editor]'s board, kept with its view model. */
@Composable
private fun boardLumber(
  id: String,
  editor: EditorViewModel,
  rack: SharedRack,
  library: LibraryViewModel,
  graph: AppGraph,
): BoardLumber =
  viewModel(key = "lumber-$id") {
    BoardLumber(
      rack,
      editor.state.map { (it.compile as? CompileResult.Ok)?.compiled },
      editor.shopProfile,
      editor.woods,
      editor.formatter,
      graph.compute,
      alsoPlannedBy = library.alsoPlannedBy(id),
    )
  }

/**
 * The editor for design [id], once it is read. Its view model lives in a store of its own, cleared
 * when the editor leaves the screen, so reopening a design starts from the file: a sync, or a
 * change in Woods or Shop, can have changed it meanwhile.
 */
@Composable
internal fun EditorRoute(
  id: String,
  library: LibraryViewModel,
  controller: AppController,
  graph: AppGraph,
  rack: SharedRack,
  nav: ShellNavigation,
  newEditor: (BoardDesign) -> EditorViewModel,
  newRack: () -> RackViewModel,
) {
  val loaded by produceState<Loaded?>(null, id) { value = Loaded(library.load(id)) }
  val design = loaded?.design
  if (loaded != null && design == null) {
    // The file went away (or cannot be read) between the library listing and the click.
    LaunchedEffect(id) { nav.openDesignGone() }
  }
  if (design == null) return
  val owner = remember(id) { EditorStoreOwner() }
  DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
  CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
    val editor = viewModel(key = "editor-$id") { newEditor(design) }
    val lumber by boardLumber(id, editor, rack, library, graph).state.collectAsState()
    DisposableEffect(editor) {
      controller.openEditor = editor
      onDispose { if (controller.openEditor === editor) controller.openEditor = null }
    }
    val deleted = editor.state.collectAsState().value.deleted
    LaunchedEffect(deleted) { if (deleted) nav.openDesignGone() }
    val focus = LocalFocusManager.current
    val snackbars = remember { SnackbarHostState() }
    val export = rememberPacketExport(editor, rack, graph.dialogs, graph.browser, snackbars)
    RegisterActions(
      controller,
      mapOf(
        // As the buttons do: a field being typed in would keep showing its text otherwise.
        AppAction.UNDO to
          {
            focus.clearFocus()
            editor.undo()
          },
        AppAction.REDO to
          {
            focus.clearFocus()
            editor.redo()
          },
        AppAction.EXPORT_PACKET to
          {
            focus.clearFocus()
            if (editor.state.value.compile is CompileResult.Ok) export()
          },
      ),
    )
    EditorScreen(
      editor,
      lumber,
      onPieceDetails = rememberPieceDetails(newRack),
      // Choosing Designs in a design goes to the list.
      onBack = { nav.select(Destination.DESIGNS) },
      onExport = export,
      snackbars = snackbars,
      paintKeys = { RegisterActions(controller, it) },
    )
  }
}

private class Loaded(val design: BoardDesign?)

private class EditorStoreOwner : ViewModelStoreOwner {
  override val viewModelStore = ViewModelStore()
}
