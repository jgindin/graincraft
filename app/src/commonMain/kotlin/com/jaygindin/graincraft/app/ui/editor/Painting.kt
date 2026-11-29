package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.core.design.Cell
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.flood
import com.jaygindin.graincraft.core.design.mirrorCells
import com.jaygindin.graincraft.core.design.paint
import com.jaygindin.graincraft.core.fabrication.pixelGridError
import kotlinx.coroutines.flow.update

/**
 * The pattern as a grid to paint: a pixel grid that passes [pixelGridError]. A damaged file's grid,
 * whose cells do not match its size or palette, is null, so no edit indexes a cell it lacks.
 */
internal val PatternSpec.paintableGrid: PatternSpec.PixelGrid?
  get() = (this as? PatternSpec.PixelGrid)?.takeIf { pixelGridError(it) == null }

internal val EditorViewModel.grid: PatternSpec.PixelGrid?
  get() = state.value.design.pattern.paintableGrid

/**
 * Applies [change] to the pixel grid as one edit; a design with another pattern, or a grid that is
 * not [paintableGrid], is left alone.
 */
internal fun EditorViewModel.editGrid(
  key: String? = null,
  change: (PatternSpec.PixelGrid) -> PatternSpec.PixelGrid,
) =
  edit(key) { design ->
    val pattern = design.pattern.paintableGrid ?: return@edit design
    design.copy(pattern = change(pattern))
  }

/** Starts a stroke: the cells painted until [endStroke] are one undo step. */
fun EditorViewModel.beginStroke() {
  strokeCount++
  paintMutable.update { it.copy(painting = true) }
}

/**
 * Paints [cells], and their mirror images when the toggles are on, with the current entry. Cells
 * outside the grid are ignored; a cell that already has the colour records nothing.
 *
 * The toggles mean the board as it is shown: its rows lie along the length, left to right, and its
 * columns across the width, top to bottom. So left-right reflects rows and top-bottom columns,
 * which `mirrorCells` calls top-bottom and left-right in the grid's own terms.
 */
fun EditorViewModel.paintCells(cells: Collection<Cell>) {
  val paint = paintState.value
  editGrid("paint-$strokeCount".takeIf { paint.painting }) { grid ->
    val all = cells.flatMap {
      mirrorCells(
        it,
        grid.columns,
        grid.rows,
        leftRight = paint.mirrorTopBottom,
        topBottom = paint.mirrorLeftRight,
      )
    }
    grid.paint(all, paint.current)
  }
}

fun EditorViewModel.endStroke() = paintMutable.update { it.copy(painting = false) }

/** Flood-fills the region at [at] with the current entry, as one undo step. */
fun EditorViewModel.fill(at: Cell) {
  val current = paintState.value.current
  editGrid { it.flood(at, current) }
}

/** Makes the entry at [at] the current one. The design is not touched, so nothing is undoable. */
fun EditorViewModel.pick(at: Cell) {
  val grid = grid ?: return
  if (at.column !in 0 until grid.columns || at.row !in 0 until grid.rows) return
  val index = grid.cells[at.row * grid.columns + at.column]
  paintMutable.update { it.copy(current = index) }
}
