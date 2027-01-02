package com.gindin.graincraft.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.gindin.graincraft.app.data.loadDesign
import com.gindin.graincraft.app.ui.editor.finish
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** A place the rail or the library leads to: a destination's screen, or a design in its editor. */
internal data class Place(val destination: Destination, val designId: String? = null)

private val DESIGN_LIST = Place(Destination.DESIGNS)

/** How many places back remembers. */
internal const val MAX_PLACES = 20

/** The [places] visited, in order, of which the one at [index] shows. */
private data class Visited(val places: List<Place> = listOf(DESIGN_LIST), val index: Int = 0) {
  val here: Place
    get() = places[index]

  /** These, then [place] instead of any places forward of here. */
  fun then(place: Place): Visited {
    if (place == here) return this
    val kept = (places.take(index + 1) + place).takeLast(MAX_PLACES)
    return Visited(kept, kept.lastIndex)
  }

  fun replaceHere(place: Place): Visited =
    copy(places = places.toMutableList().also { it[index] = place })

  /**
   * The first place [step]s away, back for -1 and forward for 1, that is another than here and is
   * still there.
   */
  suspend fun nearest(step: Int, canOpen: suspend (String) -> Boolean): Int? {
    var i = index + step
    while (i in places.indices) {
      val place = places[i]
      if (place != here && (place.designId == null || canOpen(place.designId))) return i
      i += step
    }
    return null
  }
}

/**
 * Where the shell is: the rail's destination, the design open in the editor, the places visited
 * before, and the requests the shortcuts make. Leaving the editor, by any route, writes its last
 * change first, and doesn't happen while that change can't be written.
 *
 * @param canOpen whether the design with an id is still there to go back to.
 * @param isCovered whether a dialog or a menu is open, which back must not leave behind.
 * @param onLeftEditor runs once the editor has gone, so the library cards show the design as it now
 *   is.
 */
internal class ShellNavigation(
  private val scope: CoroutineScope,
  private val controller: AppController,
  private val canOpen: suspend (String) -> Boolean,
  private val isCovered: () -> Boolean,
  private val onLeftEditor: () -> Unit,
) {
  private var visited by mutableStateOf(Visited())

  /** What Designs last showed, which choosing it from another destination returns to. */
  private var designs = DESIGN_LIST

  val place: Place
    get() = visited.here

  val destination: Destination
    get() = place.destination

  /** A design opened from the library, shown instead of the Designs list. */
  val openDesignId: String?
    get() = place.designId

  /** The new design dialog is showing. */
  var creatingDesign by mutableStateOf(false)

  /** The Woods search field should take the focus once it is showing. */
  var focusWoodSearch by mutableStateOf(false)

  /** The open design is being written, or is about to be. */
  private var leaving = false

  /** The id of a design that went while it was being written, until that is done. */
  private var gone: String? = null

  // How often somewhere was asked for, by which back tells that it is no longer the last to ask.
  private var requests = 0

  /** Goes to [to]. Designs is the design left open there, or the list when it shows already. */
  fun select(to: Destination) = go {
    when {
      to != Destination.DESIGNS -> it.then(Place(to))
      destination == Destination.DESIGNS -> it.then(DESIGN_LIST)
      else -> it.then(designs)
    }
  }

  fun openDesign(id: String) = go { it.then(Place(Destination.DESIGNS, id)) }

  /** The open design was deleted, or can't be read: the list takes its place. */
  fun openDesignGone() {
    // It is told only once, and the way out that is being taken may yet be given up.
    if (leaving) gone = openDesignId else go { it.replaceHere(DESIGN_LIST) }
  }

  // The window sees the keys for these two before a dialog that is open does.
  fun newDesign() {
    if (!isCovered()) go(then = { creatingDesign = true }) { it.then(DESIGN_LIST) }
  }

  fun findWood() {
    if (!isCovered()) go(then = { focusWoodSearch = true }) { it.then(Place(Destination.WOODS)) }
  }

  fun back() = step(-1)

  fun forward() = step(1)

  private fun go(then: () -> Unit = {}, next: (Visited) -> Visited) {
    if (controller.openEditor == null) {
      requests++
      show(next(visited))
      return then()
    }
    // A second click while the first leave is saving would otherwise save and leave twice.
    if (leaving) return
    requests++
    // From now, because back would count from the place that is being left.
    leaving = true
    scope.launch {
      leaveEditor {
        show(next(it))
        then()
      }
    }
  }

  private fun step(by: Int) {
    if (leaving || isCovered()) return
    val request = ++requests
    // A place chosen, or a dialog opened, while the disk is busy comes after this.
    fun isCurrent() = request == requests && !isCovered()
    val from = visited
    scope.launch {
      val to = from.nearest(by, canOpen)
      if (to == null || !isCurrent()) return@launch
      leaveEditor { if (isCurrent()) show(it.copy(index = to)) }
    }
  }

  /**
   * Writes what is being typed and the open design, then calls [move] with the places, which have
   * the design's id as it is then: a sync can have made the open board a copy under an id of its
   * own. It isn't called when the design has to stay open, because a change in it could not be
   * written. Last, the list takes the place of a design that went meanwhile.
   */
  private suspend fun leaveEditor(move: (Visited) -> Unit) {
    val editor = controller.openEditor
    leaving = true
    val written =
      try {
        editor == null || editor.finish { controller.commitTyping() }
      } finally {
        // A failed write must not block every later leave.
        leaving = false
      }
    // Until the next frame the controller can still have the editor of the place before.
    if (written && editor != null && editor.openedId == openDesignId) {
      designs = Place(Destination.DESIGNS, editor.state.value.design.id)
      move(visited.replaceHere(designs))
    } else if (written) move(visited)
    gone?.let { id ->
      gone = null
      if (designs.designId == id) designs = DESIGN_LIST
      if (openDesignId == id) openDesignGone()
    }
  }

  private fun show(next: Visited) {
    val left = openDesignId
    visited = next
    if (destination == Destination.DESIGNS) designs = place
    if (left != null && left != openDesignId) onLeftEditor()
  }
}

/** The shell's navigation, with the shortcuts that go somewhere registered. */
@Composable
internal fun rememberShellNavigation(
  controller: AppController,
  graph: AppGraph,
  onLeftEditor: () -> Unit,
): ShellNavigation {
  val scope = rememberCoroutineScope()
  val overlays = rememberOverlays()
  val navigation = remember {
    val canOpen: suspend (String) -> Boolean = { id ->
      graph.store.notices.attempt("open the design") { graph.store.loadDesign(id) } != null
    }
    ShellNavigation(scope, controller, canOpen, overlays::areOpen, onLeftEditor)
  }
  RegisterActions(
    controller,
    mapOf(
      AppAction.NEW_DESIGN to navigation::newDesign,
      AppAction.FIND_WOOD to navigation::findWood,
      AppAction.BACK to navigation::back,
      AppAction.FORWARD to navigation::forward,
    ),
  )
  return navigation
}

/**
 * Knows whether a dialog or a menu is open. Each one handles Escape through the window's navigation
 * events, which tell every input whether anything handles them; the screens under them never do.
 */
private class Overlays : NavigationEventInput() {
  var areOpen = false
    private set

  override fun onHasEnabledHandlersChanged(hasEnabledHandlers: Boolean) {
    areOpen = hasEnabledHandlers
  }
}

@Composable
private fun rememberOverlays(): Overlays {
  val overlays = remember { Overlays() }
  val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
  DisposableEffect(dispatcher) {
    dispatcher?.addInput(overlays)
    onDispose { dispatcher?.removeInput(overlays) }
  }
  return overlays
}

/**
 * [screen] as it was when [place] last showed: its tab, what was open in it and how far it was
 * scrolled. Nothing is kept once the app closes.
 */
@Composable
internal fun AsLeft(place: Place, screen: @Composable () -> Unit) {
  rememberSaveableStateHolder().SaveableStateProvider(place, screen)
}

/** The Woods search field's focus, taken whenever [navigation] asks for it. */
@Composable
internal fun rememberWoodSearchFocus(navigation: ShellNavigation): FocusRequester {
  val requester = remember { FocusRequester() }
  // Once the Woods screen is showing, so its search field is there to take the focus.
  LaunchedEffect(navigation.destination, navigation.focusWoodSearch) {
    if (navigation.focusWoodSearch && navigation.destination == Destination.WOODS) {
      withFrameNanos {}
      requester.requestFocus()
      navigation.focusWoodSearch = false
    }
  }
  return requester
}
