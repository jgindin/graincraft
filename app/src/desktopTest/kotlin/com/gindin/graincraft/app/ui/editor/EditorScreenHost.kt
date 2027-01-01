package com.gindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.App
import com.gindin.graincraft.app.AppController
import com.gindin.graincraft.app.MouseNavigation
import com.gindin.graincraft.app.onKeyEvent
import com.gindin.graincraft.app.platform.SkiaArgbImageFactory
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.diagram.LocalDiagramDispatcher
import com.gindin.graincraft.app.ui.lumber.BoardLumber
import com.gindin.graincraft.app.ui.lumber.BoardLumberState
import com.gindin.graincraft.app.ui.lumber.CheckingLumber
import com.gindin.graincraft.app.ui.lumber.LumberOfBoard
import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.LocalArgbImageFactory
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

private const val WAIT_MILLIS = 10_000L

/** An editor on real dispatchers, as the app runs it; [close] stops its background work. */
class LiveEditor(
  design: BoardDesign,
  formatter: UnitFormatter = inchFormatter,
  val store: FakeWorkspaceStore = FakeWorkspaceStore(),
  profile: StateFlow<ShopProfile> = MutableStateFlow(ShopProfile()),
  compile: (BoardDesign, Woods, ShopProfile, UnitFormatter) -> CompileResult =
    DesignCompiler::compile,
  planner: LumberPlanner = LumberPlanner(),
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  val viewModel =
    EditorViewModel(
      initial = design,
      store = store,
      woods = MutableStateFlow(Woods(emptyList())),
      profile = profile,
      formatter = MutableStateFlow(formatter),
      clock = { START_MILLIS },
      scope = scope,
      compile = compile,
    )

  val rack = sharedRack(store)

  /** The board's plan from the store's rack, as the app keeps it beside the editor. */
  val lumber =
    BoardLumber(
      rack,
      viewModel.state.map { (it.compile as? CompileResult.Ok)?.compiled },
      profile,
      viewModel.woods,
      viewModel.formatter,
      Dispatchers.Unconfined,
      scope,
      planner = planner,
    )

  fun close() {
    scope.cancel()
    rack.viewModelScope.cancel()
  }
}

/**
 * The editor screen in the app's theme, units and bitmap factory, with diagrams placed at once so
 * they are drawn when the UI is idle.
 */
@Composable
fun EditorHost(
  viewModel: EditorViewModel,
  formatter: UnitFormatter = inchFormatter,
  dark: Boolean = false,
  lumber: LumberOfBoard? = null,
) {
  GrainCraftTheme(dark) {
    CompositionLocalProvider(
      LocalUnitFormatter provides formatter,
      LocalArgbImageFactory provides SkiaArgbImageFactory,
      LocalDiagramDispatcher provides Dispatchers.Unconfined,
    ) {
      EditorScreen(viewModel, lumber, onBack = {}, onExport = {})
    }
  }
}

/**
 * Shows [design] in an editor over a rack of [pieces], waits until the screen has its first
 * compile, and with pieces its plan or what is checked for it, runs [block], then stops it. The
 * view model has a compile before the screen does, so its state alone doesn't tell.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.withEditor(
  design: BoardDesign,
  formatter: UnitFormatter = inchFormatter,
  dark: Boolean = false,
  pieces: List<StockPiece> = emptyList(),
  profile: StateFlow<ShopProfile> = MutableStateFlow(ShopProfile()),
  compile: (BoardDesign, Woods, ShopProfile, UnitFormatter) -> CompileResult =
    DesignCompiler::compile,
  planner: LumberPlanner = LumberPlanner(),
  block: ComposeUiTest.(LiveEditor) -> Unit,
) {
  val editor = LiveEditor(design, formatter, storeWith(pieces), profile, compile, planner)
  val shown = AtomicReference<LumberOfBoard?>()
  try {
    setContent {
      val lumber by editor.lumber.state.collectAsState()
      EditorHost(editor.viewModel, formatter, dark, lumber)
      SideEffect { shown.set(lumber) }
    }
    awaitUntil { showsCompile(editor.viewModel.state.value.compile) }
    val compiled = (editor.viewModel.state.value.compile as? CompileResult.Ok)?.compiled
    if (pieces.isNotEmpty() && compiled != null)
      awaitUntil {
        shown.get().let { it?.compiled === compiled && it.isReadyToShow() }
      }
    waitForIdle()
    block(editor)
  } finally {
    editor.close()
  }
}

/** That a plan is there, or that one is so long in coming that the screen says so. */
private fun LumberOfBoard?.isReadyToShow() =
  this is BoardLumberState || (this as? CheckingLumber)?.trying != null

/** Whether the editor shows [compile]: a board that can be exported, or the count of its errors. */
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.showsCompile(compile: CompileResult?): Boolean =
  when (compile) {
    is CompileResult.Ok ->
      onAllNodes(hasTestTag("editor-export") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
    is CompileResult.Failed ->
      onAllNodesWithTag("tab-issues-badge", useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isNotEmpty()
    null -> false
  }

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitTag(tag: String) {
  waitUntil(timeoutMillis = WAIT_MILLIS) {
    onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
  }
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitUntil(condition: () -> Boolean) {
  waitUntil(timeoutMillis = WAIT_MILLIS, condition = condition)
}

/** The text a node shows, or for a text field the text in it. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.textOf(tag: String): String {
  val config = onNodeWithTag(tag, useUnmergedTree = false).fetchSemanticsNode().config
  val edit = config.getOrNull(SemanticsProperties.EditableText)
  if (edit != null) return edit.text
  return config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }
}

/** Every text on screen, joined, for checking that something shows anywhere. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.allText(): String =
  onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true)
    .fetchSemanticsNodes()
    .flatMap { root -> root.allTexts() }
    .joinToString("\n")

private fun androidx.compose.ui.semantics.SemanticsNode.allTexts(): List<String> =
  config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
    children.flatMap { it.allTexts() }

/**
 * Shows the app with [design] (example A unless given) stored as design "a", opens it from the
 * library, and routes key presses to [controller]'s shortcuts as the window does.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.openInApp(
  platform: FakePlatform,
  controller: AppController = AppController(),
  design: BoardDesign = PreviewExamples.a,
) {
  platform.store.designs["a"] = design.copy(id = "a")
  setContent { ShortcutHost(platform, controller) }
  awaitTag("design-card-a")
  onNodeWithTag("design-card-a").performClick()
  awaitTag("dim-width")
}

/** The app with keys and mouse buttons routed to [controller], as the window routes them. */
@Composable
fun ShortcutHost(platform: FakePlatform, controller: AppController) {
  Box(Modifier.fillMaxSize().onPreviewKeyEvent { controller.onKeyEvent(it) }) {
    MouseNavigation(controller) { App(platform.graph, controller) }
  }
}
