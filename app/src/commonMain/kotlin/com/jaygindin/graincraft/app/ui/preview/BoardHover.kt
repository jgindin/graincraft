package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import com.jaygindin.graincraft.core.design.EdgeTreatments

private const val HOVER_FILL_ALPHA = 0.16f
private const val HOVER_STROKE_ALPHA = 0.8f

/** The board's outline on screen, its corners rounded by [edges]. */
internal fun boardShape(
  board: Size,
  edges: EdgeTreatments,
  transform: PreviewTransform,
): RoundRect {
  val rect =
    Rect(transform.toScreen(Offset.Zero), transform.toScreen(Offset(board.width, board.height)))
  return roundRect(rect, edges.cornerRadius.inches.toFloat() * transform.scale)
}

/**
 * The hovered [piece]'s highlight, clipped to the board. The preview draws it on a layer of its own
 * above the board, so moving the pointer redraws only this and never the board's pieces, which a
 * painted grid has thousands of.
 */
internal fun DrawScope.drawHover(
  piece: PreparedPiece,
  board: Size,
  edges: EdgeTreatments,
  transform: PreviewTransform,
  colors: BoardPreviewColors,
) {
  if (board.width <= 0f || board.height <= 0f) return
  clipPath(Path().apply { addRoundRect(boardShape(board, edges, transform)) }) {
    val path = transform.path(piece.polygon)
    drawPath(path, colors.highlight.copy(alpha = HOVER_FILL_ALPHA))
    drawPath(path, colors.highlight.copy(alpha = HOVER_STROKE_ALPHA), style = Stroke(2 * density))
  }
}
