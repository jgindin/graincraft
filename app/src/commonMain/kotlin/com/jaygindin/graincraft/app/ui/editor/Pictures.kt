package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.core.design.Motif
import com.jaygindin.graincraft.core.design.fitMotif
import com.jaygindin.graincraft.core.design.picturesFit

/**
 * Replaces the grid with [motif] fitted to the board and painted in the grid's woods, as one undo
 * step. The palette keeps all its woods, gaining a second if it has only one, so the current entry
 * stays valid. A design that is not a paintable grid, or whose board is outside the size range (no
 * picture fits it, see [picturesFit]), is left alone.
 */
fun EditorViewModel.applyMotif(motif: Motif) {
  val finished = state.value.design.finished
  if (!picturesFit(finished)) return
  editGrid { fitMotif(motif, finished, it.palette) }
}
