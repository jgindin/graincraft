package com.jaygindin.graincraft.app.ui.editor

import kotlinx.coroutines.flow.update

fun EditorViewModel.selectTool(tool: PaintTool) = paintMutable.update { it.copy(tool = tool) }

/** Chooses the palette entry painted with; an entry the palette does not have is ignored. */
fun EditorViewModel.selectPaletteEntry(index: Int) {
  if (index in grid?.palette?.indices ?: return) paintMutable.update { it.copy(current = index) }
}

fun EditorViewModel.setMirror(leftRight: Boolean, topBottom: Boolean) = paintMutable.update {
  it.copy(mirrorLeftRight = leftRight, mirrorTopBottom = topBottom)
}
