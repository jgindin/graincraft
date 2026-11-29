@file:OptIn(ExperimentalTestApi::class)

package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.testutil.cells
import com.jaygindin.graincraft.app.testutil.pixelGrid
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.app.ui.preview.PreviewTransform
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Cell
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.math.floor
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

private const val WIDE = 1400
private const val TALL = 900

/*
 * Example G in the editor's paint mode, and where its cells are on the canvas: 8 columns across
 * the 12" width and 10 rows along the 15" length, of maple (0), walnut (1) and cherry (2). The
 * canvas shows the board as the preview does, so a row is a column of cells on screen, the first
 * at the left.
 */

/** A blank grid of [columns] × [rows] maple cells of 1/4" on a board that size. */
internal fun blankGrid(columns: Int, rows: Int): BoardDesign =
  PreviewExamples.g.copy(
    finished = Dimensions(inch(0, rows, 4), inch(0, columns, 4), inch(1)),
    pattern =
      PatternSpec.PixelGrid(
        columns,
        rows,
        listOf("hard-maple", "black-walnut"),
        List(columns * rows) { 0 },
      ),
  )

internal fun paintEditor(
  design: BoardDesign = PreviewExamples.g,
  block: ComposeUiTest.(LiveEditor) -> Unit,
) =
  runDesktopComposeUiTest(WIDE, TALL) {
    withEditor(design) { editor ->
      onNodeWithTag("centre-paint").performClick()
      awaitTag("paint-canvas")
      block(editor)
    }
  }

/**
 * The fit the canvas makes, and a cell's side in inches: the board is fitted into the canvas above
 * its bottom band.
 */
private fun ComposeUiTest.canvasFit(editor: LiveEditor): Pair<PreviewTransform, Float> {
  waitForIdle()
  val grid = editor.viewModel.pixelGrid
  val size = onNodeWithTag("paint-canvas").fetchSemanticsNode().size
  val band = onNodeWithTag("paint-band").fetchSemanticsNode().size.height
  val inches = editor.viewModel.state.value.design.finished.width.inches.toFloat() / grid.columns
  val board = Size(grid.rows * inches, grid.columns * inches)
  return PreviewTransform.fit(board, Size(size.width.toFloat(), (size.height - band).toFloat())) to
    inches
}

/** Where the middle of [cell] is on the canvas. */
internal fun ComposeUiTest.cellCentre(editor: LiveEditor, cell: Cell): Offset {
  val (fit, inches) = canvasFit(editor)
  return fit.toScreen(Offset((cell.row + 0.5f) * inches, (cell.column + 0.5f) * inches))
}

/** The cell under [point] on the canvas as the grid is now, or null off the grid. */
internal fun ComposeUiTest.cellUnder(editor: LiveEditor, point: Offset): Cell? {
  val (fit, inches) = canvasFit(editor)
  val board = fit.toBoard(point)
  val grid = editor.viewModel.pixelGrid
  val row = floor(board.x / inches).toInt()
  val column = floor(board.y / inches).toInt()
  return if (row in 0 until grid.rows && column in 0 until grid.columns) Cell(column, row) else null
}

/**
 * Checks the hover label is gone or names the cell under [point] as the grid is now: never a cell
 * the grid no longer has, nor another cell's wood.
 */
internal fun ComposeUiTest.assertHoverMatches(editor: LiveEditor, point: Offset) {
  waitForIdle()
  if (onAllNodesWithTag("paint-hover").fetchSemanticsNodes().isEmpty()) return
  val cell = cellUnder(editor, point)
  assertNotNull(cell, "a label with no cell under the pointer: ${textOf("paint-hover")}")
  val grid = editor.viewModel.pixelGrid
  val id = grid.palette[grid.cells[cell.row * grid.columns + cell.column]]
  val name = editor.viewModel.state.value.woods.byId(id)!!.name
  assertEquals("Row ${cell.row + 1}, column ${cell.column + 1}: $name", textOf("paint-hover"))
}

internal fun ComposeUiTest.clickCell(editor: LiveEditor, cell: Cell) {
  val point = cellCentre(editor, cell)
  onNodeWithTag("paint-canvas").performMouseInput { click(point) }
  waitForIdle()
}

internal fun ComposeUiTest.dragCells(editor: LiveEditor, cells: List<Cell>) {
  val points = cells.map { cellCentre(editor, it) }
  onNodeWithTag("paint-canvas").performMouseInput {
    moveTo(points.first())
    press()
    points.drop(1).forEach { moveTo(it) }
    release()
  }
  waitForIdle()
}

internal fun cellOf(editor: LiveEditor, column: Int, row: Int): Int =
  editor.viewModel.pixelGrid.let { it.cells[row * it.columns + column] }
