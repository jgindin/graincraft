package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.AppAction
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.preview.PreviewTransform
import com.jaygindin.graincraft.app.ui.preview.PreviewView
import com.jaygindin.graincraft.app.ui.preview.ZoomButtons
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.design.Cell
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.panelCount
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.Woods

/** The theme colours the paint canvas draws with; the cells are coloured by their woods. */
@Immutable
data class PaintCanvasColors(
  val background: Color,
  val gridLine: Color,
  val outline: Color,
  val hover: Color,
)

object PaintCanvasDefaults {
  @Composable
  fun colors(): PaintCanvasColors =
    PaintCanvasColors(
      background = MaterialTheme.colorScheme.surfaceContainerHigh,
      gridLine = MaterialTheme.colorScheme.outlineVariant,
      outline = MaterialTheme.colorScheme.outline,
      hover = MaterialTheme.colorScheme.primary,
    )
}

/** Below this many pixels a cell is too small for grid lines to help, so none are drawn. */
private const val MIN_LINED_CELL_PX = 6f

/**
 * The centre pane in paint mode: the toolbar, the grid as flat cells of each wood's colour in
 * [finish], and a band with the status, the hovered cell and the zoom buttons. While anything in it
 * has focus, [paintKeys] gets the painting shortcuts, so a number typed into a field stays the
 * field's.
 */
@Composable
internal fun PaintPane(
  viewModel: EditorViewModel,
  grid: PatternSpec.PixelGrid,
  boardWidth: Length,
  woods: Woods,
  finish: Finish,
  paintKeys: @Composable (Map<AppAction, () -> Unit>) -> Unit,
  modifier: Modifier = Modifier,
) {
  val paint by viewModel.paintState.collectAsState()
  var focused by remember { mutableStateOf(false) }
  var showPictures by remember { mutableStateOf(false) }
  val focus = remember { FocusRequester() }
  // Entering paint mode puts the keys on the canvas at once.
  LaunchedEffect(Unit) { focus.requestFocus() }
  if (focused) paintKeys(paintActions(viewModel))
  Column(modifier.onFocusChanged { focused = it.hasFocus }) {
    PaintToolbar(
      paint,
      onTool = viewModel::selectTool,
      onMirror = { lr, tb -> viewModel.setMirror(lr, tb) },
      picturesEnabled = picturesFitBoard(viewModel),
      onPictures = { showPictures = true },
    )
    val geometry =
      GridGeometry(grid.columns, grid.rows, (boardWidth.inches / grid.columns).toFloat())
    val view = remember(geometry.board) { PreviewView(geometry.board) }
    // Read only where it is drawn, so hovering never redraws the cells. A new grid size forgets
    // it: the pointer may rest over a cell that undo or a resize has taken away.
    val hovered = remember(grid.columns, grid.rows) { mutableStateOf<Cell?>(null) }
    val input = remember(viewModel) { PaintInput(viewModel) }
    val colours = PaintCanvasDefaults.colors()
    Box(Modifier.weight(1f).fillMaxWidth().background(colours.background)) {
      PaintCanvas(
        grid,
        geometry,
        view,
        cellColours(grid, woods, finish, colours),
        colours,
        hovered,
        input,
        Modifier.fillMaxSize().focusRequester(focus).focusable(),
        onHover = { hovered.value = it },
        onPress = { focus.requestFocus() },
      )
      PaintBand(grid, boardWidth, woods, hovered, view, Modifier.align(Alignment.BottomCenter))
    }
  }
  if (showPictures) EditorPicturesDialog(viewModel, grid) { showPictures = false }
}

private fun paintActions(viewModel: EditorViewModel): Map<AppAction, () -> Unit> =
  mapOf<AppAction, () -> Unit>(
    AppAction.BRUSH to { viewModel.selectTool(PaintTool.BRUSH) },
    AppAction.FILL to { viewModel.selectTool(PaintTool.FILL) },
    AppAction.PICK to { viewModel.selectTool(PaintTool.PICK) },
  ) + AppAction.SPECIES.mapIndexed { i, action -> action to { viewModel.selectPaletteEntry(i) } }

/**
 * Each palette entry's flat colour: its wood's base tone, or the outline for an unknown wood. The
 * picture thumbnails share it, so a picture looks as it will on the canvas.
 */
internal fun cellColours(
  grid: PatternSpec.PixelGrid,
  woods: Woods,
  finish: Finish,
  colours: PaintCanvasColors,
): List<Color> =
  grid.palette.map { id ->
    val wood = woods.byId(id) ?: return@map colours.outline
    Color((if (finish == Finish.OILED) wood.oiled else wood.raw).base.argb)
  }

@Composable
private fun PaintCanvas(
  grid: PatternSpec.PixelGrid,
  geometry: GridGeometry,
  view: PreviewView,
  cellColours: List<Color>,
  colours: PaintCanvasColors,
  hovered: State<Cell?>,
  input: PaintInput,
  modifier: Modifier,
  onHover: (Cell?) -> Unit,
  onPress: () -> Unit,
) {
  Box(
    modifier
      .testTag("paint-canvas")
      .onSizeChanged { view.viewport = it }
      .pointerInput(view, geometry, input) {
        paintGestures(view, geometry, input, onPress, onHover)
      },
  ) {
    // The grid redraws only when the cells or the view change; the hover ring has its own layer.
    Canvas(Modifier.fillMaxSize()) {
      drawCells(grid, geometry, view.transform, cellColours)
      drawGridLines(geometry, view.transform, colours)
    }
    Canvas(Modifier.fillMaxSize()) {
      hovered.value?.let { drawHover(it, geometry, view.transform, colours.hover) }
    }
  }
}

/** Each row's runs of one wood as one rectangle, so a large grid stays quick to draw. */
private fun DrawScope.drawCells(
  grid: PatternSpec.PixelGrid,
  geometry: GridGeometry,
  transform: PreviewTransform,
  colours: List<Color>,
) {
  val side = geometry.cell * transform.scale
  for (row in 0 until grid.rows) {
    var start = 0
    while (start < grid.columns) {
      val index = grid.cells[row * grid.columns + start]
      var end = start + 1
      while (end < grid.columns && grid.cells[row * grid.columns + end] == index) end++
      val corner = transform.toScreen(Offset(row * geometry.cell, start * geometry.cell))
      drawRect(colours[index], corner, Size(side, side * (end - start)))
      start = end
    }
  }
}

private fun DrawScope.drawGridLines(
  geometry: GridGeometry,
  transform: PreviewTransform,
  colours: PaintCanvasColors,
) {
  val topLeft = transform.toScreen(Offset.Zero)
  val bottomRight = transform.toScreen(Offset(geometry.board.width, geometry.board.height))
  val side = geometry.cell * transform.scale
  if (side >= MIN_LINED_CELL_PX) {
    for (row in 1 until geometry.rows) {
      val x = topLeft.x + row * side
      drawLine(colours.gridLine, Offset(x, topLeft.y), Offset(x, bottomRight.y))
    }
    for (column in 1 until geometry.columns) {
      val y = topLeft.y + column * side
      drawLine(colours.gridLine, Offset(topLeft.x, y), Offset(bottomRight.x, y))
    }
  }
  drawRect(
    colours.outline,
    topLeft,
    Size(bottomRight.x - topLeft.x, bottomRight.y - topLeft.y),
    style = Stroke(1.dp.toPx()),
  )
}

private fun DrawScope.drawHover(
  cell: Cell,
  geometry: GridGeometry,
  transform: PreviewTransform,
  colour: Color,
) {
  val corner = transform.toScreen(Offset(cell.row * geometry.cell, cell.column * geometry.cell))
  val side = geometry.cell * transform.scale
  drawRect(colour, corner, Size(side, side), style = Stroke(2.dp.toPx()))
}

/**
 * The status ("24 × 32 cells · 1/2" · 9 panels"), the hovered cell's row, column and wood, and the
 * zoom buttons. It reports its height so the fitted grid stays above it.
 */
@Composable
private fun PaintBand(
  grid: PatternSpec.PixelGrid,
  boardWidth: Length,
  woods: Woods,
  hovered: State<Cell?>,
  view: PreviewView,
  modifier: Modifier,
) {
  val formatter = LocalUnitFormatter.current
  val panels = remember(grid) { grid.panelCount() }
  val status =
    "${grid.columns} × ${grid.rows} cells · ${formatter.format(boardWidth / grid.columns)} · " +
      if (panels == 1) "1 panel" else "$panels panels"
  Row(
    modifier
      .fillMaxWidth()
      .onSizeChanged { view.reservedBottom = it.height }
      .testTag("paint-band")
      .padding(Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
  ) {
    BandLabel(status, "paint-status")
    hovered.value?.let { cell ->
      val id = grid.palette[grid.cells[cell.row * grid.columns + cell.column]]
      val name = woods.byId(id)?.name ?: id
      BandLabel("Row ${cell.row + 1}, column ${cell.column + 1}: $name", "paint-hover")
    }
    Box(Modifier.weight(1f))
    ZoomButtons(view, Modifier)
  }
}

@Composable
private fun BandLabel(text: String, tag: String) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shadowElevation = 1.dp,
  ) {
    Text(
      text,
      style = MaterialTheme.typography.labelLarge,
      modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs).testTag(tag),
    )
  }
}
