package com.gindin.graincraft.app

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
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.isExpanded
import com.gindin.graincraft.app.ui.diagram.LocalDiagramDispatcher
import com.gindin.graincraft.app.ui.editor.EditorViewModel
import com.gindin.graincraft.app.ui.editor.KeptUndo
import com.gindin.graincraft.app.ui.library.LibraryScreen
import com.gindin.graincraft.app.ui.library.LibraryViewModel
import com.gindin.graincraft.app.ui.preview.LocalArgbImageFactory
import com.gindin.graincraft.app.ui.rack.RackScreen
import com.gindin.graincraft.app.ui.settings.HostDevice
import com.gindin.graincraft.app.ui.settings.SettingsScreen
import com.gindin.graincraft.app.ui.settings.SettingsViewModel
import com.gindin.graincraft.app.ui.settings.StorageCard
import com.gindin.graincraft.app.ui.shop.ShopScreen
import com.gindin.graincraft.app.ui.shop.ShopViewModel
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.app.ui.theme.ThemeChoice
import com.gindin.graincraft.app.ui.woods.WoodsScreen
import com.gindin.graincraft.app.ui.woods.WoodsViewModel
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.units.UnitFormatter
import kotlinx.coroutines.flow.Flow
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
  val woodsViewModel = keptWoods(graph, controller)
  val shopViewModel = viewModel { ShopViewModel(graph.store) }
  val rack = keptRack(graph, controller)
  RegisterTyping(controller, shopViewModel)
  val woods by woodsViewModel.woods.collectAsState()
  val profile by shopViewModel.profile.collectAsState()
  val library = libraryViewModel(graph, rack, woodsViewModel, shopViewModel) { formatterNow }
  // Thumbnails are compiled from these, so they are rebuilt when any of them changes.
  LaunchedEffect(formatter, woods, profile) { library.inputsChanged() }
  EmptyTheTrash(graph)
  val nav = rememberShellNavigation(controller, graph, library::refresh)
  val woodSearch = rememberWoodSearchFocus(nav)
  val newEditor = rememberEditorFactory(graph, woodsViewModel, shopViewModel, formatterFlow)
  val notices = rememberStoreNotices(graph)
  val woodName = { id: String -> woodsViewModel.woods.value.byId(id)?.name }
  FollowSyncEvents(graph, HostDevice.COMPUTER, { formatterNow }, woodName, controller::tells)

  GrainCraftTheme(dark) {
    CompositionLocalProvider(*appLocals(formatter, graph)) {
      AppScaffold(nav.destination, nav::select, notices) {
        AsLeft(nav.place) {
          when (nav.destination) {
            Destination.DESIGNS ->
              DesignsDestination(
                nav,
                library,
                controller,
                graph,
                rack,
                newEditor,
              )
            else ->
              RailScreen(
                nav.destination,
                settingsViewModel,
                woodsViewModel,
                shopViewModel,
                rack,
                graph,
                version,
                woodSearch,
                RackDesigns(library.names, nav::openDesign),
              )
          }
        }
      }
    }
  }
}

@Composable
private fun libraryViewModel(
  graph: AppGraph,
  rack: SharedRack,
  woods: WoodsViewModel,
  shop: ShopViewModel,
  formatter: () -> UnitFormatter,
): LibraryViewModel = viewModel {
  LibraryViewModel(graph, rack, { woods.woods.value }, { shop.profile.value }, formatter)
}

/** The open design's editor, or the library when none is open. */
@Composable
private fun DesignsDestination(
  nav: ShellNavigation,
  library: LibraryViewModel,
  controller: AppController,
  graph: AppGraph,
  rack: SharedRack,
  newEditor: (BoardDesign) -> EditorViewModel,
) {
  val openId = nav.openDesignId
  if (openId != null) {
    EditorRoute(openId, library, controller, graph, rack, nav, newEditor)
  } else {
    LibraryScreen(
      library,
      onOpen = nav::openDesign,
      creating = nav.creatingDesign,
      onCreatingChange = { nav.creatingDesign = it },
    )
  }
}

/** Opens a design in an editor that follows the app's woods, shop profile and units. */
@Composable
private fun rememberEditorFactory(
  graph: AppGraph,
  woods: WoodsViewModel,
  shop: ShopViewModel,
  formatter: StateFlow<UnitFormatter>,
): (BoardDesign) -> EditorViewModel {
  val keptUndo = remember { KeptUndo() }
  return { design ->
    EditorViewModel(
      design,
      graph.store,
      woods.woods,
      shop.profile,
      formatter,
      graph.clock,
      graph.storage.state.value.deviceName,
      compileDispatcher = graph.compute,
      keptUndo = keptUndo,
      lumberPlanner = graph.lumberPlanner,
    )
  }
}

/** Deletes the designs that have been in the trash long enough, once as the app starts. */
@Composable
internal fun EmptyTheTrash(graph: AppGraph) {
  LaunchedEffect(Unit) {
    graph.store.notices.attempt("empty the trash") { graph.store.purgeTrash(graph.clock()) }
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

/** The saved designs, for the lumber they hold: their [names] by id, and how to [open] one. */
internal class RackDesigns(val names: Flow<Map<String, String>>, val open: (String) -> Unit)

/** The screen of a [destination] other than Designs, in the desktop app and the viewer alike. */
@Composable
internal fun RailScreen(
  destination: Destination,
  settingsViewModel: SettingsViewModel,
  woodsViewModel: WoodsViewModel,
  shopViewModel: ShopViewModel,
  rack: SharedRack,
  graph: AppGraph,
  version: String,
  woodSearch: FocusRequester,
  designs: RackDesigns,
  onDesktop: Boolean = true,
) {
  when (destination) {
    Destination.SETTINGS ->
      SettingsScreen(
        viewModel = settingsViewModel,
        version = version,
        onOpenPage = graph.browser::openPage,
      ) {
        StorageCard(
          graph.storage,
          graph.clock,
          dataFolder = graph.store.rootDescription.takeIf { onDesktop },
          onOpenFolder = { graph.browser.openFolder(graph.store.rootDescription) },
          onOpenPage = graph.browser::openPage,
        )
      }
    Destination.WOODS -> WoodsScreen(woodsViewModel, woodSearch)
    Destination.SHOP -> ShopScreen(shopViewModel)
    Destination.LUMBER ->
      RackScreen(
        viewModel { graph.newRack(rack, woodsViewModel, shopViewModel, designs.names) },
        onOpenBoard = designs.open,
        detailsBeside = !onDesktop && isExpanded(),
      )
    else -> PlaceholderScreen(destination)
  }
}
