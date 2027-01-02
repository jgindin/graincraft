package com.gindin.graincraft.app.viewer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.gindin.graincraft.app.Destination

/** One screen of the viewer. */
internal sealed interface ViewerKey {
  data class Screen(val destination: Destination) : ViewerKey

  data class Board(val id: String) : ViewerKey
}

/**
 * Where the viewer is: the chosen destination, and the board open under Designs. The board stays
 * open while another destination shows, so coming back to Designs finds it as it was left.
 */
internal class ViewerNavigation(
  destination: MutableState<Destination>,
  openBoard: MutableState<String?>,
) {
  var destination by destination
    private set

  private var boardId by openBoard

  /** The screens back goes through, the one on show last. Every way out passes Designs. */
  val backStack: List<ViewerKey>
    get() = buildList {
      add(ViewerKey.Screen(Destination.DESIGNS))
      boardId?.let { add(ViewerKey.Board(it)) }
      if (destination != Destination.DESIGNS) add(ViewerKey.Screen(destination))
    }

  /** Goes to [to]; choosing Designs while it shows goes back to the list. */
  fun select(to: Destination) {
    if (to == Destination.DESIGNS && destination == Destination.DESIGNS) boardId = null
    destination = to
  }

  /** Opens a board from the designs, or from a piece of lumber it holds. */
  fun openBoard(id: String) {
    boardId = id
    destination = Destination.DESIGNS
  }

  fun closeBoard(id: String) {
    if (boardId == id) boardId = null
  }

  fun back() {
    if (destination != Destination.DESIGNS) destination = Destination.DESIGNS else boardId = null
  }
}

/** A [ViewerNavigation] that outlasts the window being turned, and the system ending the app. */
@Composable
internal fun rememberViewerNavigation(): ViewerNavigation {
  val destination = rememberSaveable { mutableStateOf(Destination.DESIGNS) }
  val openBoard = rememberSaveable { mutableStateOf<String?>(null) }
  return remember(destination, openBoard) { ViewerNavigation(destination, openBoard) }
}
