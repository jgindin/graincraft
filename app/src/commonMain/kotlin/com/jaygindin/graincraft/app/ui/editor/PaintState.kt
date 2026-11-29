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
 * is not undone and not saved. The mirrors are as the board is shown, with its length left to
 * right: [mirrorLeftRight] also paints each cell's reflection across the middle of the length, and
 * [mirrorTopBottom] across the middle of the width.
 */
data class PaintState(
  val tool: PaintTool = PaintTool.BRUSH,
  val current: Int = 0,
  val mirrorLeftRight: Boolean = false,
  val mirrorTopBottom: Boolean = false,
  val painting: Boolean = false,
)
