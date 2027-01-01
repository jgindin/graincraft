package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Which planned pieces show how to cut them, by id. The screen keeps the [ids], because the results
 * leave the composition while the preview shows.
 *
 * @param onDetails shows the details of the piece with an id over the design.
 */
internal class OpenPieces(ids: MutableState<Set<String>>, val onDetails: (String) -> Unit) {
  private var ids by ids

  operator fun contains(id: String) = id in ids

  fun toggle(id: String) {
    ids = if (id in ids) ids - id else ids + id
  }
}
