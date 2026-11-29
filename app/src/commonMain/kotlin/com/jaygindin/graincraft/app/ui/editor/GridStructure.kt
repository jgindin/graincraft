package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.core.design.paintedCellsLostBy
import com.jaygindin.graincraft.core.design.resized
import com.jaygindin.graincraft.core.design.withoutPaletteEntry
import com.jaygindin.graincraft.core.fabrication.PALETTE_SIZE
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
  // Read before the edit, which keeps the entry within the shorter palette.
  val current = paintState.value.current
  editGrid { it.withoutPaletteEntry(index, replacement) }
  if (grid?.palette?.size == before) return
  val kept = if (current == index) replacement else current
  paintMutable.update { it.copy(current = if (kept > index) kept - 1 else kept) }
}

/**
 * Adds [speciesId] to the end of the palette and paints with it, as one undo step. A wood the
 * palette has, or a ninth, is refused: a second entry of one wood would merge with the first.
 */
fun EditorViewModel.addPaletteEntry(speciesId: String) {
  val palette = grid?.palette ?: return
  if (speciesId in palette || palette.size >= PALETTE_SIZE.last) return
  editGrid { it.copy(palette = it.palette + speciesId) }
  paintMutable.update { it.copy(current = palette.size) }
}
