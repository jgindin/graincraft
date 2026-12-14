package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.Motif
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.PixelPicture
import com.jaygindin.graincraft.core.design.fitMotif
import com.jaygindin.graincraft.core.design.picturesFit
import com.jaygindin.graincraft.core.design.pieceCount
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.math.min
import kotlin.math.roundToInt

private val DIALOG_WIDTH = 720.dp
private val CARD_WIDTH = 160.dp
internal val THUMBNAIL_HEIGHT = 96.dp

/** The tag, and the selection key, of [picture]'s card. */
internal val PixelPicture.key: String
  get() = "picture-${name.lowercase()}"

/**
 * Whether the editor's board can take a picture. Outside the size range no picture fits, so the
 * Pictures buttons are disabled; the size field shows why.
 */
@Composable
internal fun picturesFitBoard(viewModel: EditorViewModel): Boolean {
  val state by viewModel.state.collectAsState()
  return picturesFit(state.design.finished)
}

/**
 * [PicturesDialog] for the editor's grid, with the typed [InitialsCards] after the pictures,
 * applying the chosen picture as one undo step. Both Pictures buttons open this, so they offer the
 * same cards. A board that leaves the size range closes it, since no picture can be fitted to it.
 */
@Composable
internal fun EditorPicturesDialog(
  viewModel: EditorViewModel,
  grid: PatternSpec.PixelGrid,
  onDismiss: () -> Unit,
) {
  val state by viewModel.state.collectAsState()
  if (!picturesFit(state.design.finished)) {
    LaunchedEffect(Unit) { onDismiss() }
    return
  }
  PicturesDialog(
    grid,
    state.design.finished,
    state.woods,
    state.finish,
    extraCards = { selectedKey, onSelect ->
      InitialsCards(grid, state.design.finished, state.woods, state.finish, selectedKey, onSelect)
    },
    onApply = viewModel::applyMotif,
    onDismiss = onDismiss,
  )
}

/**
 * Offers the ready-made pictures, each fitted to a board of [finished] size and shown in [grid]'s
 * woods, and applies the chosen one. [extraCards] go below the pictures, at the body's full width.
 * The selection is a card's key and its motif: an [extraCards] card can be selected while it has no
 * motif yet, and Apply waits until it has one.
 */
@Composable
internal fun PicturesDialog(
  grid: PatternSpec.PixelGrid,
  finished: Dimensions,
  woods: Woods,
  finish: Finish,
  extraCards:
    @Composable
    (selectedKey: String?, onSelect: (key: String, motif: Motif?) -> Unit) -> Unit =
    { _, _ ->
    },
  onApply: (Motif) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedKey by remember { mutableStateOf<String?>(null) }
  var selectedMotif by remember { mutableStateOf<Motif?>(null) }
  val select: (String, Motif?) -> Unit = { key, motif ->
    selectedKey = key
    selectedMotif = motif
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
    modifier = Modifier.width(DIALOG_WIDTH).testTag("pictures-dialog"),
    title = { Text("Start from a picture") },
    text = {
      Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
      ) {
        Text(
          "Shown in your woods at this board's size. Applying replaces the current painting; " +
            "you can paint over it, and Undo brings the painting back.",
          style = MaterialTheme.typography.bodyMedium,
        )
        PictureCards(grid, finished, woods, finish, selectedKey, select)
        extraCards(selectedKey, select)
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          selectedMotif?.let(onApply)
          onDismiss()
        },
        enabled = selectedMotif != null,
        modifier = Modifier.testTag("pictures-apply"),
      ) {
        Text("Apply")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("pictures-cancel")) {
        Text("Cancel")
      }
    },
  )
}

/**
 * A card for each [PixelPicture], in rows that wrap, each row's cards as tall as its tallest. A
 * picture too fine for the board has its card disabled, showing the board blank, and says why; one
 * with a finer motif has a Finer switch, which the card's selection and thumbnail follow.
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow is still experimental in Compose foundation
@Composable
private fun PictureCards(
  grid: PatternSpec.PixelGrid,
  finished: Dimensions,
  woods: Woods,
  finish: Finish,
  selectedKey: String?,
  onSelect: (String, Motif?) -> Unit,
) {
  // Fitting is pure and quick, so the cards are fitted here rather than off the main thread.
  val fitted =
    remember(grid, finished) { PixelPicture.entries.map { fitPicture(it, finished, grid.palette) } }
  val blank = remember(grid, finished) { fitMotif(BLANK, finished, grid.palette) }
  val finerOn = remember { mutableStateMapOf<PixelPicture, Boolean>() }
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalArrangement = Arrangement.spacedBy(Spacing.md),
  ) {
    fitted.forEach { fit ->
      val picture = fit.picture
      val finer = fit.finer != null && finerOn[picture] == true
      val motif = picture.finer.takeIf { finer } ?: picture.motif
      PictureCard(
        PictureCardSpec(picture.key, picture.title, if (finer) fit.finer else fit.grid, blank),
        isSelected = selectedKey == picture.key,
        woods = woods,
        finish = finish,
        onClick = { onSelect(picture.key, motif) },
        modifier = Modifier.width(CARD_WIDTH).fillMaxRowHeight(),
      ) {
        when {
          fit.grid == null -> TooFineLine("${picture.key}-reason")
          picture.finer != null ->
            FinerControls(picture.key, fit.finer?.let(::pieceCount), finer) { on ->
              finerOn[picture] = on
              onSelect(picture.key, picture.finer.takeIf { on } ?: picture.motif)
            }
        }
      }
    }
  }
}

// A one-cell motif of background: fitted, it is the blank board that a card shows when its
// picture doesn't fit.
private val BLANK = Motif(listOf("."), tiled = false)

/**
 * A card's [key] and [title], and its picture [fitted] to the board, or null if it doesn't fit,
 * when the card shows the board [blank].
 */
private class PictureCardSpec(
  val key: String,
  val title: String,
  val fitted: PatternSpec.PixelGrid?,
  val blank: PatternSpec.PixelGrid,
)

/**
 * One picture's card: a thumbnail of the fitted picture with the title and [extra] below it. A
 * picture that doesn't fit shows the board blank, and its card is disabled.
 */
@Composable
private fun PictureCard(
  spec: PictureCardSpec,
  isSelected: Boolean,
  woods: Woods,
  finish: Finish,
  onClick: () -> Unit,
  modifier: Modifier,
  extra: @Composable () -> Unit,
) {
  PictureCardFrame(spec.key, isSelected, onClick, modifier, enabled = spec.fitted != null) {
    Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
      MotifThumbnail(
        spec.fitted ?: spec.blank,
        woods,
        finish,
        Modifier.fillMaxWidth().height(THUMBNAIL_HEIGHT),
      )
      Text(spec.title, style = MaterialTheme.typography.titleSmall)
      extra()
    }
  }
}

/**
 * The card every choice in the dialog sits in, tagged [key] and selectable as a radio button unless
 * it is not [enabled]. A selected card has a primary-coloured border.
 */
@Composable
internal fun PictureCardFrame(
  key: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier,
  enabled: Boolean = true,
  content: @Composable () -> Unit,
) {
  OutlinedCard(
    onClick = onClick,
    enabled = enabled,
    border =
      if (isSelected) BorderStroke(Spacing.xs / 2, MaterialTheme.colorScheme.primary)
      else CardDefaults.outlinedCardBorder(),
    modifier =
      modifier
        .semantics {
          role = Role.RadioButton
          this.selected = isSelected
        }
        .testTag(key),
  ) {
    content()
  }
}

/**
 * [grid] as flat cells of each wood's colour, fitted and centred in the space it is given, laid out
 * as the paint canvas shows the board: its rows left to right along the length. Each row's run of
 * one wood is one rectangle, as on the canvas, with its edges on whole pixels: cells only a few
 * pixels wide would otherwise show the card through anti-aliased seams between them.
 */
@Composable
internal fun MotifThumbnail(
  grid: PatternSpec.PixelGrid,
  woods: Woods,
  finish: Finish,
  modifier: Modifier,
) {
  val canvasColours = PaintCanvasDefaults.colors()
  val colours = cellColours(grid, woods, finish, canvasColours)
  Canvas(modifier) {
    val side = min(size.width / grid.rows, size.height / grid.columns)
    val origin =
      Offset((size.width - side * grid.rows) / 2, (size.height - side * grid.columns) / 2)
    for (row in 0 until grid.rows) {
      var start = 0
      while (start < grid.columns) {
        val index = grid.cells[row * grid.columns + start]
        var end = start + 1
        while (end < grid.columns && grid.cells[row * grid.columns + end] == index) end++
        val topLeft = Offset(edge(origin.x, row, side), edge(origin.y, start, side))
        val bottomRight = Offset(edge(origin.x, row + 1, side), edge(origin.y, end, side))
        drawRect(
          colours[index],
          topLeft,
          Size(bottomRight.x - topLeft.x, bottomRight.y - topLeft.y),
        )
        start = end
      }
    }
    drawRect(
      canvasColours.outline,
      origin,
      Size(side * grid.rows, side * grid.columns),
      style = Stroke(1.dp.toPx()),
    )
  }
}

/** The pixel the [index]th cell edge of [side] from [start] falls on. */
private fun edge(start: Float, index: Int, side: Float): Float =
  (start + index * side).roundToInt().toFloat()
