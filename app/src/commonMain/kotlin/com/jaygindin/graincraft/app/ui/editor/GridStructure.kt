package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.core.design.paintedCellsLostBy
import com.jaygindin.graincraft.core.design.resized
import com.jaygindin.graincraft.core.design.withoutPaletteEntry
import kotlinx.coroutines.flow.update

/**
 * Resizes the grid, keeping the top-left, as one undo step. It does not ask first: the screen
 * checks [paintedCellsLost] and confirms with the user.
 */
fun EditorViewModel.resizeGrid(columns: Int, rows: Int) = editGrid { it.resized(columns, rows) }

/** How many painted cells resizing to `columns` × `rows` would drop; 0 for another pattern. */
fun EditorViewModel.paintedCellsLost(columns: Int, rows: Int): Int =
  grid?.paintedCellsLostBy(columns, rows) ?: 0

/**
 * Removes palette entry [index], repainting its cells with [replacement], as one undo step. The
 * last entry stays. The current entry follows its wood to its new place.
 */
fun EditorViewModel.removePaletteEntry(index: Int, replacement: Int) {
  val before = grid?.palette?.size ?: return
  editGrid { it.withoutPaletteEntry(index, replacement) }
  if (grid?.palette?.size == before) return
  paintMutable.update {
    val kept = if (it.current == index) replacement else it.current
    it.copy(current = if (kept > index) kept - 1 else kept)
  }
}
