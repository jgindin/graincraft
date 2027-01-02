package com.gindin.graincraft.app.viewer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.LocalListDetailSceneScope
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.gindin.graincraft.app.AppGraph
import com.gindin.graincraft.app.AppInfo
import com.gindin.graincraft.app.Destination
import com.gindin.graincraft.app.EmptyTheTrash
import com.gindin.graincraft.app.FollowSyncEvents
import com.gindin.graincraft.app.RackDesigns
import com.gindin.graincraft.app.RailScreen
import com.gindin.graincraft.app.appLocals
import com.gindin.graincraft.app.icon
import com.gindin.graincraft.app.isDark
import com.gindin.graincraft.app.platform.PacketPrinter
import com.gindin.graincraft.app.rememberStoreNotices
import com.gindin.graincraft.app.tagName
import com.gindin.graincraft.app.ui.components.SystemBarIcons
import com.gindin.graincraft.app.ui.library.alsoPlannedBy
import com.gindin.graincraft.app.ui.lumber.BoardLumber
import com.gindin.graincraft.app.ui.settings.HostDevice
import com.gindin.graincraft.app.ui.settings.LocalHostDevice
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.compile.CompileResult
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.painterResource

/** The app that shows boards without editing them, which is what Android runs. */
@Composable
fun ViewerApp(graph: AppGraph, printer: PacketPrinter) =
  ViewerShell(graph, printer, AppInfo.VERSION)

/** [ViewerApp] with the version passed in, so screenshots do not change with every release. */
@Composable
internal fun ViewerShell(graph: AppGraph, printer: PacketPrinter, version: String) {
  val models = rememberViewerModels(graph)
  val settings by models.settings.settings.collectAsState()
  val formatter by models.units.formatter.collectAsState()
  val navigation = rememberViewerNavigation()
  val notices = rememberStoreNotices(graph)
  CommitTypingWhenTheAppIsLeft()
  EmptyTheTrash(graph)
  FollowSyncEvents(
    graph,
    HostDevice.MOBILE,
    { models.units.formatter.value },
    { models.woods.woods.value.byId(it)?.name },
  )

  GrainCraftTheme(settings.theme.isDark()) {
    SystemBarIcons()
    CompositionLocalProvider(
      *appLocals(formatter, graph),
      LocalHostDevice provides HostDevice.MOBILE,
    ) {
      ViewerScaffold(navigation.destination, navigation::select, notices) {
        ViewerScreens(navigation, models, graph, printer, version)
      }
    }
  }
}

/**
 * Takes the focus from the field being typed in when the app leaves the screen, which commits it:
 * Android can end an app that is out of sight without telling it.
 */
@Composable
private fun CommitTypingWhenTheAppIsLeft() {
  val focus = LocalFocusManager.current
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { focus.clearFocus() }
}

/** The destinations along the bottom of a phone or down the side of a tablet, and [content]. */
@Composable
private fun ViewerScaffold(
  current: Destination,
  onSelect: (Destination) -> Unit,
  notices: SnackbarHostState,
  content: @Composable () -> Unit,
) {
  NavigationSuiteScaffold(
    navigationSuiteItems = {
      Destination.entries.forEach { destination ->
        item(
          selected = destination == current,
          onClick = { onSelect(destination) },
          icon = { Icon(painterResource(destination.icon), contentDescription = null) },
          label = { Text(destination.label) },
          modifier = Modifier.testTag("nav-${destination.tagName}"),
        )
      }
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) {
    Box(Modifier.fillMaxSize()) {
      content()
      SnackbarHost(
        notices,
        Modifier.align(Alignment.BottomCenter).padding(Spacing.lg).testTag("app-notice"),
      )
    }
  }
}

/** The screen [navigation] is at, with an open board beside the designs where both fit. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class) // the list-detail strategy is still experimental
@Composable
private fun ViewerScreens(
  navigation: ViewerNavigation,
  models: ViewerModels,
  graph: AppGraph,
  printer: PacketPrinter,
  version: String,
) {
  // Only the desktop has a shortcut that takes the focus to the Woods search field.
  val woodSearch = remember { FocusRequester() }
  NavDisplay(
    backStack = navigation.backStack,
    onBack = navigation::back,
    entryDecorators =
      listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator(),
      ),
    sceneStrategies = listOf(rememberListDetailSceneStrategy()),
  ) { key ->
    when (key) {
      is ViewerKey.Board ->
        NavEntry(key, metadata = ListDetailSceneStrategy.detailPane()) {
          BoardRoute(key.id, navigation, models, graph, printer)
        }
      ViewerKey.Screen(Destination.DESIGNS) ->
        NavEntry(key, metadata = ListDetailSceneStrategy.listPane { NoBoardChosen() }) {
          DesignsScreen(models.library, navigation::openBoard)
        }
      is ViewerKey.Screen ->
        NavEntry(key) {
          RailScreen(
            key.destination,
            models.settings,
            models.woods,
            models.shop,
            models.rack,
            graph,
            version,
            woodSearch,
            RackDesigns(models.library.names, navigation::openBoard),
            onDesktop = false,
          )
        }
    }
  }
}

/** The open board [id]. A board whose file is gone goes back to the designs. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class) // the list-detail strategy is still experimental
@Composable
private fun BoardRoute(
  id: String,
  navigation: ViewerNavigation,
  models: ViewerModels,
  graph: AppGraph,
  printer: PacketPrinter,
) {
  val board = viewModel {
    BoardViewModel(
      load = { models.library.load(id) },
      outsideChanges = graph.store.outsideChanges,
      woods = models.woods.woods,
      profile = models.shop.profile,
      formatter = models.units.formatter,
      compileDispatcher = graph.compute,
      planner = graph.lumberPlanner,
    )
  }
  val lumber = viewModel {
    BoardLumber(
      models.rack,
      board.state.map { ((it as? BoardUiState.Ready)?.compile as? CompileResult.Ok)?.compiled },
      models.shop.profile,
      models.woods.woods,
      models.units.formatter,
      graph.compute,
      alsoPlannedBy = models.library.alsoPlannedBy(id),
      names = models.library.names,
      planner = graph.lumberPlanner,
    )
  }
  val lumberState by lumber.state.collectAsState()
  val state by board.state.collectAsState()
  if (state is BoardUiState.Gone) {
    LaunchedEffect(id) {
      navigation.closeBoard(id)
      models.library.refresh()
    }
  }
  val snackbars = remember { SnackbarHostState() }
  val besideTheDesigns = LocalListDetailSceneScope.current != null
  val print = rememberPacketPrint(board, models.rack, printer, snackbars)
  BoardScreen(
    board,
    lumberState,
    onBack = if (besideTheDesigns) null else navigation::back,
    onPrint = print.start,
    packetWaiting = print.isWaiting,
    snackbars = snackbars,
    actions = lumber,
  )
}

/** Fills the space beside the designs until one is chosen. */
@Composable
private fun NoBoardChosen() {
  Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
    Text(
      "Choose a design",
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.testTag("board-none"),
    )
  }
}
