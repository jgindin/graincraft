package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.components.Hint
import com.jaygindin.graincraft.app.ui.editor.Finish
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.EdgeTreatments
import com.jaygindin.graincraft.core.layout.BoardLayout
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_fit_screen
import graincraft.app.generated.resources.ic_zoom_in
import graincraft.app.generated.resources.ic_zoom_out
import kotlin.math.pow
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** The theme colours the preview's chrome uses; the board itself is coloured by its woods. */
@Immutable
data class BoardPreviewColors(
  val background: Color,
  val outline: Color,
  val groove: Color,
  val shadow: Color,
  val highlight: Color,
)

object BoardPreviewDefaults {
  @Composable
  fun colors(): BoardPreviewColors =
    BoardPreviewColors(
      background = MaterialTheme.colorScheme.surfaceContainerHigh,
      outline = MaterialTheme.colorScheme.outline,
      groove = MaterialTheme.colorScheme.outline,
      shadow = MaterialTheme.colorScheme.scrim,
      highlight = MaterialTheme.colorScheme.surfaceContainerLowest,
    )
}

private const val BUTTON_ZOOM = 1.5f

/**
 * The finished board as it will look, each piece textured with its species' grain in [finish], with
 * rounded corners and a juice groove from [edges]. Zoom with the scroll wheel, two fingers or the
 * buttons, pan by dragging, and hover a piece, or press and hold it, to see where it came from.
 * With [showDimensions], the actual size shows under the board, and [target] beside it when they
 * differ.
 */
@OptIn(ExperimentalMaterial3Api::class) // TooltipBox is still experimental in Material 3
@Composable
fun BoardPreview(
  layout: BoardLayout,
  woods: Woods,
  finish: Finish,
  edges: EdgeTreatments,
  target: Dimensions,
  showDimensions: Boolean,
  modifier: Modifier = Modifier,
  colors: BoardPreviewColors = BoardPreviewDefaults.colors(),
) {
  val images = LocalArgbImageFactory.current
  val cache = remember(images) { TextureCache(images) }
  val pieces = remember(layout, woods, finish) { prepareBoard(layout, woods, finish) }
  val board = Size(layout.size.length.inches.toFloat(), layout.size.width.inches.toFloat())
  val view = remember(board) { PreviewView(board) }
  var pointer by remember { mutableStateOf<Offset?>(null) }
  val hovered = pointer?.let { p -> pieces.firstOrNull { it.contains(view.transform.toBoard(p)) } }
  // Its own lock, not the one all tooltips share: a zoom button keeps focus after a click, and
  // a focused control's tooltip would otherwise refuse the board's until the focus moves.
  val tooltip =
    rememberTooltipState(isPersistent = true, mutatorMutex = remember { MutatorMutex() })
  LaunchedEffect(hovered) { if (hovered != null) tooltip.show() else tooltip.dismiss() }

  Box(modifier.background(colors.background).onSizeChanged { view.viewport = it }) {
    TooltipBox(
      positionProvider = remember(pointer) { BesidePointer(pointer ?: Offset.Zero) },
      tooltip = {
        hovered?.let {
          PlainTooltip {
            Text(
              it.piece.label(woods),
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.testTag("preview-tooltip"),
            )
          }
        }
      },
      state = tooltip,
      focusable = false,
      enableUserInput = false,
    ) {
      BoardCanvas(pieces, board, edges, view, cache, colors, hovered) { pointer = it }
    }
    ControlsBand(
      view,
      if (showDimensions) layout.size to target else null,
      Modifier.align(Alignment.BottomCenter),
    )
  }
}

/**
 * The board, on a layer of its own, and the [hovered] piece's highlight above it; pointer moves go
 * to [onPointer], null when the pointer leaves. A finger counts as the pointer only while it is
 * held still, so panning and zooming do not name every piece they pass.
 */
@Composable
private fun BoardCanvas(
  pieces: List<PreparedPiece>,
  board: Size,
  edges: EdgeTreatments,
  view: PreviewView,
  cache: TextureCache,
  colors: BoardPreviewColors,
  hovered: PreparedPiece?,
  onPointer: (Offset?) -> Unit,
) {
  // Clipped to the pane, so a zoomed board and its drop shadow never draw over a neighbouring pane.
  Box(Modifier.fillMaxSize().clipToBounds()) {
    // The board has a layer of its own, so a hover, which redraws only the highlight above
    // it, never draws the board's pieces again.
    Canvas(
      Modifier.fillMaxSize()
        .testTag("preview-canvas")
        .graphicsLayer()
        .pointerInput(view) {
          awaitPointerEventScope {
            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.first()
              when (event.type) {
                PointerEventType.Scroll -> {
                  view.zoomAt(WHEEL_ZOOM.pow(-change.scrollDelta.y), change.position)
                  change.consume()
                }
                PointerEventType.Exit -> onPointer(null)
                // A finger that lifts never exits, so its last place must be forgotten here.
                else if change.type == PointerType.Touch ->
                  if (event.changes.none { it.pressed }) onPointer(null)
                else -> onPointer(change.position)
              }
            }
          }
        }
        .pointerInput(view) {
          detectTransformGestures { centroid, pan, zoom, _ ->
            if (zoom != 1f) view.zoomAt(zoom, centroid)
            view.pan(pan)
          }
        }
        .pointerInput(view) { detectTapGestures(onLongPress = { onPointer(it) }) },
    ) {
      drawBoard(pieces, board, edges, view.transform, cache, colors)
    }
    Canvas(Modifier.fillMaxSize()) {
      hovered?.let { drawHover(it, board, edges, view.transform, colors) }
    }
  }
}

/**
 * The band along the bottom with the zoom pill and, when [dimensions] (actual to target) is given,
 * the size label, which moves above the pill where the two do not fit side by side. It reports its
 * height so the fitted board stays above it.
 */
@Composable
private fun ControlsBand(
  view: PreviewView,
  dimensions: Pair<Dimensions, Dimensions>?,
  modifier: Modifier,
) {
  Layout(
    content = {
      ZoomButtons(view, Modifier)
      dimensions?.let { (actual, target) -> DimensionsLabel(actual, target, Modifier) }
    },
    modifier =
      modifier.fillMaxWidth().onSizeChanged { view.reservedBottom = it.height }.padding(Spacing.md),
  ) { measurables, constraints ->
    val loose = constraints.copy(minWidth = 0, minHeight = 0)
    val pill = measurables.first().measure(loose)
    val label = measurables.getOrNull(1)?.measure(loose)
    val width = constraints.maxWidth
    val gap = Spacing.sm.roundToPx()
    val labelWidth = label?.width ?: 0
    // The label stays in the middle of the band, so the pill needs its room on both sides.
    val stacked = label != null && labelWidth + 2 * (pill.width + gap) > width
    val labelHeight = label?.height ?: 0
    val height = if (stacked) labelHeight + gap + pill.height else maxOf(labelHeight, pill.height)
    val band = IntSize(width, height)
    layout(width, height) {
      fun Placeable.placeAt(alignment: Alignment) =
        place(alignment.align(IntSize(this.width, this.height), band, layoutDirection))
      pill.placeAt(if (stacked) Alignment.BottomEnd else Alignment.CenterEnd)
      label?.placeAt(if (stacked) Alignment.TopCenter else Alignment.Center)
    }
  }
}

/** Zoom out, zoom in and fit, in a floating pill; the paint canvas uses them too. */
@Composable
internal fun ZoomButtons(view: PreviewView, modifier: Modifier) {
  // A floating pill, so the controls read as sitting above the board when it reaches under them.
  Surface(
    modifier,
    shape = MaterialTheme.shapes.extraLarge,
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shadowElevation = 2.dp,
  ) {
    Row(
      Modifier.padding(Spacing.xs),
      horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
      ZoomButton("preview-zoom-out", "Zoom out", Res.drawable.ic_zoom_out) {
        view.zoomAt(1f / BUTTON_ZOOM)
      }
      ZoomButton("preview-zoom-in", "Zoom in", Res.drawable.ic_zoom_in) { view.zoomAt(BUTTON_ZOOM) }
      ZoomButton("preview-fit", "Fit the board to the view", Res.drawable.ic_fit_screen, view::fit)
    }
  }
}

/** One zoom control, which says what it does when hovered; the tooltip shows above the pill. */
@Composable
private fun ZoomButton(tag: String, hint: String, icon: DrawableResource, onClick: () -> Unit) {
  Hint(hint, tag, above = true) {
    IconButton(onClick = onClick, modifier = Modifier.testTag(tag)) {
      Icon(painterResource(icon), contentDescription = hint)
    }
  }
}

/** The board's size, with the target in brackets when the fit changed it. */
@Composable
private fun DimensionsLabel(actual: Dimensions, target: Dimensions, modifier: Modifier) {
  val formatter = LocalUnitFormatter.current
  val text =
    if (actual == target) formatter.size(actual)
    else "${formatter.size(actual)} (target ${formatter.size(target)})"
  Surface(
    modifier,
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shadowElevation = 1.dp,
  ) {
    Text(
      text,
      style = MaterialTheme.typography.labelLarge,
      modifier =
        Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
          .testTag("preview-dimensions"),
    )
  }
}

private fun UnitFormatter.size(d: Dimensions): String =
  "${format(d.length)} × ${format(d.width)} × ${format(d.thickness)}"

/** Puts a tooltip just below and to the right of the pointer, flipping where it would not fit. */
private class BesidePointer(private val pointer: Offset) : PopupPositionProvider {
  override fun calculatePosition(
    anchorBounds: IntRect,
    windowSize: IntSize,
    layoutDirection: LayoutDirection,
    popupContentSize: IntSize,
  ): IntOffset {
    val at = IntOffset(anchorBounds.left + pointer.x.toInt(), anchorBounds.top + pointer.y.toInt())
    val x =
      if (at.x + GAP + popupContentSize.width <= windowSize.width) at.x + GAP
      else at.x - GAP - popupContentSize.width
    val y =
      if (at.y + GAP + popupContentSize.height <= windowSize.height) at.y + GAP
      else at.y - GAP - popupContentSize.height
    return IntOffset(x.coerceAtLeast(0), y.coerceAtLeast(0))
  }

  private companion object {
    const val GAP = 16
  }
}
