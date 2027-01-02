package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Which planned pieces show how to cut them, by id. The screen keeps the [ids], because the results
 * leave the composition while the preview shows.
 */
internal class OpenPieces(ids: MutableState<Set<String>>) {
  private var ids by ids

  operator fun contains(id: String) = id in ids

  fun toggle(id: String) {
    ids = if (id in ids) ids - id else ids + id
  }
}
