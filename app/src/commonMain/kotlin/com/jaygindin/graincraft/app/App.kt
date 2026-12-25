package com.jaygindin.graincraft.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jaygindin.graincraft.app.sync.SyncEvent
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.diagram.LocalDiagramDispatcher
import com.jaygindin.graincraft.app.ui.editor.EditorViewModel
import com.jaygindin.graincraft.app.ui.library.LibraryScreen
import com.jaygindin.graincraft.app.ui.library.LibraryViewModel
import com.jaygindin.graincraft.app.ui.preview.LocalArgbImageFactory
import com.jaygindin.graincraft.app.ui.rack.RackScreen
import com.jaygindin.graincraft.app.ui.rack.RackViewModel
import com.jaygindin.graincraft.app.ui.settings.SettingsScreen
import com.jaygindin.graincraft.app.ui.settings.SettingsViewModel
import com.jaygindin.graincraft.app.ui.settings.StorageCard
import com.jaygindin.graincraft.app.ui.settings.syncNotice
import com.jaygindin.graincraft.app.ui.shop.ShopScreen
import com.jaygindin.graincraft.app.ui.shop.ShopViewModel
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import com.jaygindin.graincraft.app.ui.woods.WoodsScreen
import com.jaygindin.graincraft.app.ui.woods.WoodsViewModel
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.units.UnitFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The whole app: theme and units from the settings, the rail, and the current screen. */
@Composable
fun App(graph: AppGraph, controller: AppController = remember { AppController() }) =
  AppShell(graph, AppInfo.VERSION, controller)

/** [App] with the version passed in, so screenshots do not change with every release. */
@Composable
internal fun AppShell(
  graph: AppGraph,
  version: String,
  controller: AppController = remember { AppController() },
) {
  val settingsViewModel = viewModel { SettingsViewModel(graph.store) }
  RegisterSettings(controller, settingsViewModel)
  val settings by settingsViewModel.settings.collectAsState()
  val dark = settings.theme.isDark()
  val formatter =
    remember(settings.units, settings.precision) {
      UnitFormatter(settings.units, settings.precision)
    }
  val formatterNow by rememberUpdatedState(formatter)
  val formatterFlow = rememberFlowOf(formatter)
  // One of each for the whole app, so the library and the editor see the same woods and profile.
  val woodsViewModel = viewModel { WoodsViewModel(graph.store) }
  val shopViewModel = viewModel { ShopViewModel(graph.store) }
  RegisterTyping(controller, shopViewModel)
  val woods by woodsViewModel.woods.collectAsState()
  val profile by shopViewModel.profile.collectAsState()
  val libraryViewModel = libraryViewModel(graph, woodsViewModel, shopViewModel) { formatterNow }
  // Thumbnails are compiled from these, so they are rebuilt when any of them changes.
  LaunchedEffect(formatter, woods, profile) { libraryViewModel.inputsChanged() }
  LaunchedEffect(Unit) { graph.store.purgeTrash(graph.clock()) }
  val nav = rememberShellNavigation(controller, onLeftEditor = libraryViewModel::refresh)
  val woodSearch = rememberWoodSearchFocus(nav)
  val notices = rememberStoreNotices(graph)
  FollowSyncEvents(
    graph,
    controller,
    { formatterNow },
    { woodsViewModel.woods.value.byId(it)?.name },
  )

  GrainCraftTheme(dark) {
    CompositionLocalProvider(*appLocals(formatter, graph)) {
      AppScaffold(
        current = nav.destination,
        onSelect = nav::select,
        notices = notices,
      ) {
        when (nav.destination) {
          Destination.DESIGNS ->
            DesignsDestination(
              nav,
              libraryViewModel,
              controller,
              graph,
              editorFactory(graph, woodsViewModel, shopViewModel, formatterFlow),
            )
          else ->
            RailScreen(
              nav.destination,
              settingsViewModel,
              woodsViewModel,
              shopViewModel,
              graph,
              version,
              woodSearch,
            )
        }
      }
    }
  }
}

@Composable
private fun libraryViewModel(
  graph: AppGraph,
  woods: WoodsViewModel,
  shop: ShopViewModel,
  formatter: () -> UnitFormatter,
): LibraryViewModel = viewModel {
  LibraryViewModel(graph, { woods.woods.value }, { shop.profile.value }, formatter)
}

/** The open design's editor, or the library when none is open. */
@Composable
private fun DesignsDestination(
  nav: ShellNavigation,
  library: LibraryViewModel,
  controller: AppController,
  graph: AppGraph,
  newEditor: (BoardDesign) -> EditorViewModel,
) {
  val openId = nav.openDesignId
  if (openId != null) {
    EditorRoute(openId, library::load, controller, graph, onBack = nav::back, newEditor)
  } else {
    LibraryScreen(
      library,
      onOpen = { nav.openDesignId = it },
      creating = nav.creatingDesign,
      onCreatingChange = { nav.creatingDesign = it },
    )
  }
}

/** Opens a design in an editor that follows the app's woods, shop profile and units. */
private fun editorFactory(
  graph: AppGraph,
  woods: WoodsViewModel,
  shop: ShopViewModel,
  formatter: StateFlow<UnitFormatter>,
): (BoardDesign) -> EditorViewModel = { design ->
  EditorViewModel(
    design,
    graph.store,
    woods.woods,
    shop.profile,
    formatter,
    graph.clock,
    graph.storage.state.value.deviceName,
    compileDispatcher = graph.compute,
  )
}

/** Tells the owner what syncs decided, except about the open board: its editor does that itself. */
@Composable
private fun FollowSyncEvents(
  graph: AppGraph,
  controller: AppController,
  formatter: () -> UnitFormatter,
  woodName: (String) -> String?,
) {
  LaunchedEffect(graph.storage) {
    graph.storage.syncing.events.collect { event ->
      val open = controller.openEditor?.state?.value?.design?.id
      val shownThere =
        event is SyncEvent.CopyKept && (open == event.originalId || open == event.copyId)
      if (!shownThere) {
        val here = graph.storage.state.value.deviceName
        val text = syncNotice(event, here, formatter(), woodName)
        graph.store.notices.add(text)
      }
    }
  }
}

/** Shows each of the store's notices once, such as a settings file it had to keep aside. */
@Composable
internal fun rememberStoreNotices(graph: AppGraph): SnackbarHostState {
  val host = remember { SnackbarHostState() }
  LaunchedEffect(graph.store) {
    // One at a time: the collector waits while a notice shows, then sees what is left.
    graph.store.notices.pending.collect { pending ->
      for (notice in pending) {
        graph.store.notices.dismiss(notice)
        host.showSnackbar(notice, withDismissAction = true, duration = SnackbarDuration.Long)
      }
    }
  }
  return host
}

@Composable
internal fun ThemeChoice.isDark(): Boolean =
  when (this) {
    ThemeChoice.SYSTEM -> isSystemInDarkTheme()
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
  }

/** [value] as a flow that follows it, for a view model that reacts to it changing. */
@Composable
private fun <T> rememberFlowOf(value: T): StateFlow<T> {
  val flow = remember { MutableStateFlow(value) }
  SideEffect { flow.value = value }
  return flow
}

/**
 * What every screen reads from the composition: the units, the platform's bitmap factory and where
 * build diagrams place their labels.
 */
internal fun appLocals(formatter: UnitFormatter, graph: AppGraph) =
  arrayOf(
    LocalUnitFormatter provides formatter,
    LocalArgbImageFactory provides graph.images,
    LocalDiagramDispatcher provides graph.compute,
  )

/** The screen of a [destination] other than Designs, in the desktop app and the viewer alike. */
@Composable
internal fun RailScreen(
  destination: Destination,
  settingsViewModel: SettingsViewModel,
  woodsViewModel: WoodsViewModel,
  shopViewModel: ShopViewModel,
  graph: AppGraph,
  version: String,
  woodSearch: FocusRequester,
  onDesktop: Boolean = true,
) {
  when (destination) {
    Destination.SETTINGS ->
      SettingsScreen(
        viewModel = settingsViewModel,
        version = version,
      ) {
        StorageCard(
          graph.storage,
          graph.clock,
          device = if (onDesktop) "computer" else "device",
          dataFolder = graph.store.rootDescription.takeIf { onDesktop },
          onOpenFolder = { graph.browser.openFolder(graph.store.rootDescription) },
          onOpenPage = graph.browser::openPage,
        )
      }
    Destination.WOODS -> WoodsScreen(woodsViewModel, woodSearch)
    Destination.SHOP -> ShopScreen(shopViewModel)
    Destination.RACK ->
      RackScreen(
        viewModel {
          RackViewModel(
            graph.store,
            woodsViewModel.woods,
            shopViewModel.profile,
            graph.clock,
            graph.newId,
            graph.compute,
          )
        },
      )
    else -> PlaceholderScreen(destination)
  }
}
