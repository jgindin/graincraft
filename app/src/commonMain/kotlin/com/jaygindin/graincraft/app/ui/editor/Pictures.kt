package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.core.design.Motif
import com.jaygindin.graincraft.core.design.fitMotif
import com.jaygindin.graincraft.core.design.motifFits

/**
 * Replaces the grid with [motif] fitted to the board and painted in the grid's woods, as one undo
 * step. The palette keeps all its woods, gaining a second if it has only one, so the current entry
 * stays valid. A design that is not a paintable grid, or whose board the motif does not fit (see
 * [motifFits]: outside the size range, or too fine for quarter-inch cells), is left alone.
 */
fun EditorViewModel.applyMotif(motif: Motif) {
  val finished = state.value.design.finished
  if (!motifFits(motif, finished)) return
  editGrid { fitMotif(motif, finished, it.palette) }
}
