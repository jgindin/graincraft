package com.jaygindin.graincraft.app.ui.editor

/** What a click or drag on the paint canvas does. */
enum class PaintTool {
  BRUSH,
  FILL,
  PICK,
}

/**
 * The painting controls: the tool, the palette entry painted with ([current]), the mirror toggles,
 * and whether a stroke is in progress. It belongs to the editor session, not to the design, so it
 * is not undone and not saved.
 */
data class PaintState(
  val tool: PaintTool = PaintTool.BRUSH,
  val current: Int = 0,
  val mirrorLeftRight: Boolean = false,
  val mirrorTopBottom: Boolean = false,
  val painting: Boolean = false,
)
