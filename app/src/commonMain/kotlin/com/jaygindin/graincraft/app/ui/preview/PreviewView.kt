package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize

/** How much one notch of the scroll wheel zooms the preview and the paint canvas. */
internal const val WHEEL_ZOOM = 1.2f

/**
 * The zoom and pan state of the board preview and the paint canvas. Until the user zooms or pans,
 * the board stays fitted, so it follows the viewport as the window is resized.
 */
internal class PreviewView(val board: Size) {
  var viewport by mutableStateOf(IntSize.Zero)

  /** The height of the bottom band of controls, which the fitted board keeps clear of. */
  var reservedBottom by mutableStateOf(0)
  private var moved by mutableStateOf<PreviewTransform?>(null)

  private val usable: Size
    get() =
      Size(
        viewport.width.toFloat(),
        (viewport.height - reservedBottom).coerceAtLeast(0).toFloat(),
      )

  private val fitted: PreviewTransform
    get() = PreviewTransform.fit(board, usable)

  val transform: PreviewTransform
    get() = moved ?: fitted

  private val centre: Offset
    get() = Offset(usable.width / 2f, usable.height / 2f)

  fun zoomAt(factor: Float, focus: Offset = centre) {
    // The fitted scale follows the viewport, so the zoom limits do too.
    val current = transform.copy(fitScale = fitted.fitScale)
    moved = current.zoomAt(factor, focus)
  }

  fun pan(by: Offset) {
    moved = transform.pan(by)
  }

  fun fit() {
    moved = null
  }
}
