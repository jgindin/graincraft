package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isPrimaryPressed
import com.jaygindin.graincraft.app.ui.preview.PreviewView
import com.jaygindin.graincraft.app.ui.preview.WHEEL_ZOOM
import com.jaygindin.graincraft.core.design.Cell
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow

/**
 * Where a pixel grid's cells lie on the board, in inches, as the preview shows it: row `r` along
 * the length (x) and column `c` across the width (y), each cell [cell] inches square.
 */
internal data class GridGeometry(val columns: Int, val rows: Int, val cell: Float) {
  val board: Size
    get() = Size(rows * cell, columns * cell)

  /** The cell under [point] on the board, or null off the grid. */
  fun cellAt(point: Offset): Cell? {
    val row = floor(point.x / cell).toInt()
    val column = floor(point.y / cell).toInt()
    return if (row in 0 until rows && column in 0 until columns) Cell(column, row) else null
  }
}

/**
 * The cells on a straight line from [from] to [to], both included, with no gaps between them, so a
 * fast drag that skips cells between two pointer events still paints a continuous line.
 */
internal fun cellsBetween(from: Cell, to: Cell): List<Cell> {
  val dc = to.column - from.column
  val dr = to.row - from.row
  val steps = max(abs(dc), abs(dr))
  if (steps == 0) return listOf(from)
  return (0..steps).map { i ->
    Cell(
      from.column + (dc * i * 2 + steps).floorDiv(steps * 2),
      from.row + (dr * i * 2 + steps).floorDiv(steps * 2),
    )
  }
}

/** What a press, a drag and a release on the canvas do with the current tool. */
internal class PaintInput(private val viewModel: EditorViewModel) {
  private var last: Cell? = null
  private var stroking = false

  fun press(at: Cell?) {
    at ?: return
    when (viewModel.paintState.value.tool) {
      PaintTool.BRUSH -> {
        viewModel.beginStroke()
        stroking = true
        last = at
        viewModel.paintCells(listOf(at))
      }
      PaintTool.FILL -> viewModel.fill(at)
      PaintTool.PICK -> viewModel.pick(at)
    }
  }

  fun drag(to: Cell?) {
    if (!stroking || to == null) return
    val from = last ?: to
    if (from == to) return
    viewModel.paintCells(cellsBetween(from, to))
    last = to
  }

  fun release() {
    if (stroking) viewModel.endStroke()
    stroking = false
    last = null
  }
}

/**
 * The canvas's pointer: the primary button paints with [input], any other button drags to pan, the
 * wheel zooms about the pointer, and [onHover] follows the cell under it. A stroke cut short (the
 * canvas leaving the screen mid-drag) still ends, so it compiles.
 */
internal suspend fun PointerInputScope.paintGestures(
  view: PreviewView,
  geometry: GridGeometry,
  input: PaintInput,
  onPress: () -> Unit,
  onHover: (Cell?) -> Unit,
) {
  awaitPointerEventScope {
    var panFrom: Offset? = null
    try {
      while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.first()
        val at = geometry.cellAt(view.transform.toBoard(change.position))
        when (event.type) {
          PointerEventType.Scroll -> {
            view.zoomAt(WHEEL_ZOOM.pow(-change.scrollDelta.y), change.position)
            change.consume()
          }
          PointerEventType.Press -> {
            onPress()
            if (event.buttons.isPrimaryPressed) input.press(at) else panFrom = change.position
          }
          PointerEventType.Release -> {
            input.release()
            panFrom = null
          }
          PointerEventType.Exit -> onHover(null)
          else -> {
            onHover(at)
            input.drag(at)
            panFrom?.let {
              view.pan(change.position - it)
              panFrom = change.position
            }
          }
        }
      }
    } finally {
      input.release()
    }
  }
}
