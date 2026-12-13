package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.preview.ColorSwatch
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.compile.message
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.GRID_SIZE
import com.jaygindin.graincraft.core.fabrication.PALETTE_SIZE
import com.jaygindin.graincraft.core.fabrication.pixelGridError
import com.jaygindin.graincraft.core.wood.Woods
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_add
import graincraft.app.generated.resources.ic_delete
import graincraft.app.generated.resources.ic_edit
import graincraft.app.generated.resources.ic_image
import org.jetbrains.compose.resources.painterResource

private val SWATCH = 18.dp
private val ROW_ICON = 20.dp

/** A resize or a palette removal that waits for the user to confirm it. */
private class GridConfirmations {
  /** The columns and rows asked for, and how many painted cells they would drop. */
  var resize by mutableStateOf<Triple<Int, Int, Int>?>(null)

  /** The palette entry to remove, whose cells need another wood. */
  var removal by mutableStateOf<Int?>(null)
}

/**
 * A pixel grid's columns and rows, its palette (each wood a chip that chooses it for painting, with
 * a Remove button; Add wood takes another from the catalog, up to 8), Suggest woods, Edit picture,
 * which shows the grid to paint, and Pictures…, which offers a ready-made picture to start from.
 * Dropping painted cells by resizing, or removing a wood that cells use, asks first. A grid that is
 * not paintable, from a damaged file, shows only why.
 */
@Composable
internal fun PixelGridParams(
  pattern: PatternSpec.PixelGrid,
  woods: Woods,
  viewModel: EditorViewModel,
  suggest: @Composable () -> Unit,
  onEditPicture: () -> Unit,
) {
  val broken = pixelGridError(pattern)
  if (broken != null) {
    Text(
      broken.message(LocalUnitFormatter.current),
      color = MaterialTheme.colorScheme.error,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.testTag("grid-error"),
    )
    return
  }
  GridFields(pattern, woods, viewModel, suggest, onEditPicture)
}

/** A paintable grid's fields; see [PixelGridParams]. */
@Composable
private fun GridFields(
  pattern: PatternSpec.PixelGrid,
  woods: Woods,
  viewModel: EditorViewModel,
  suggest: @Composable () -> Unit,
  onEditPicture: () -> Unit,
) {
  val confirm = remember { GridConfirmations() }
  var showPictures by remember { mutableStateOf(false) }
  fun resize(columns: Int, rows: Int) {
    val lost = viewModel.paintedCellsLost(columns, rows)
    if (lost > 0) confirm.resize = Triple(columns, rows, lost)
    else viewModel.resizeGrid(columns, rows)
  }
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
      CountField(
        "Columns",
        "Across the width",
        pattern.columns,
        "grid-columns",
        Modifier.weight(1f),
      ) {
        resize(it, pattern.rows)
      }
      CountField("Rows", "Along the length", pattern.rows, "grid-rows", Modifier.weight(1f)) {
        resize(pattern.columns, it)
      }
    }
    Palette(pattern, woods, viewModel) { i ->
      if (i in pattern.cells) confirm.removal = i
      else viewModel.removePaletteEntry(i, if (i == 0) 1 else 0)
    }
    suggest()
    PictureButtons(onEditPicture, picturesFitBoard(viewModel)) { showPictures = true }
  }
  if (showPictures) EditorPicturesDialog(viewModel, pattern) { showPictures = false }
  confirm.resize?.let { (columns, rows, lost) ->
    ResizeDialog(
      lost,
      onConfirm = {
        confirm.resize = null
        viewModel.resizeGrid(columns, rows)
      },
      onCancel = { confirm.resize = null },
    )
  }
  confirm.removal?.let { index ->
    ReplacementDialog(
      pattern,
      woods,
      index,
      onReplace = { replacement ->
        confirm.removal = null
        viewModel.removePaletteEntry(index, replacement)
      },
      onCancel = { confirm.removal = null },
    )
  }
}

/** Edit picture, which shows the grid to paint, and Pictures…, which offers one to start from. */
@Composable
private fun PictureButtons(
  onEditPicture: () -> Unit,
  picturesEnabled: Boolean,
  onPictures: () -> Unit,
) {
  FilledTonalButton(onClick = onEditPicture, modifier = Modifier.testTag("grid-edit-picture")) {
    Icon(
      painterResource(Res.drawable.ic_edit),
      contentDescription = null,
      modifier = Modifier.size(ROW_ICON),
    )
    Text("Edit picture", Modifier.padding(start = Spacing.sm))
  }
  OutlinedButton(
    onClick = onPictures,
    enabled = picturesEnabled,
    modifier = Modifier.testTag("grid-pictures"),
  ) {
    Icon(
      painterResource(Res.drawable.ic_image),
      contentDescription = null,
      modifier = Modifier.size(ROW_ICON),
    )
    Text("Pictures…", Modifier.padding(start = Spacing.sm))
  }
}

/**
 * A whole number from 1 to 144, applied when the user presses Enter or leaves the field, so typing
 * "24" never resizes to 2 on the way. The field then shows [value] again until the grid changes.
 * [direction] says which way the count runs on the board: the canvas shows the length left to
 * right, so the columns stack down it and the rows run across it.
 */
@Composable
private fun CountField(
  label: String,
  direction: String,
  value: Int,
  tag: String,
  modifier: Modifier,
  onCommit: (Int) -> Unit,
) {
  var text by remember { mutableStateOf(value.toString()) }
  LaunchedEffect(value) { text = value.toString() }
  fun commit() {
    val n = text.trim().toIntOrNull()
    if (n != null && n in GRID_SIZE && n != value) onCommit(n)
    // The field shows the grid's size: the new one once it applies, the old one if it is refused.
    text = value.toString()
  }
  OutlinedTextField(
    value = text,
    onValueChange = { text = it },
    singleLine = true,
    label = { Text(label) },
    isError = text.trim().toIntOrNull()?.let { it !in GRID_SIZE } ?: true,
    supportingText = { Text("$direction\n${GRID_SIZE.first} to ${GRID_SIZE.last}") },
    keyboardOptions =
      KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
    keyboardActions = KeyboardActions(onDone = { commit() }),
    modifier =
      modifier.testTag(tag).onFocusChanged {
        if (!it.isFocused && text != value.toString()) commit()
      },
  )
}

/** The palette's woods, numbered as keys 1 to 8 choose them, then Add wood. */
@Composable
private fun Palette(
  pattern: PatternSpec.PixelGrid,
  woods: Woods,
  viewModel: EditorViewModel,
  onRemove: (Int) -> Unit,
) {
  val paint by viewModel.paintState.collectAsState()
  Text("Palette", style = MaterialTheme.typography.labelLarge)
  pattern.palette.forEachIndexed { i, id ->
    val wood = woods.byId(id)
    Row(verticalAlignment = Alignment.CenterVertically) {
      FilterChip(
        selected = paint.current == i,
        onClick = { viewModel.selectPaletteEntry(i) },
        label = { Text("${i + 1}  ${wood?.name ?: id}") },
        leadingIcon = { ColorSwatch(wood?.raw?.base, size = SWATCH) },
        modifier = Modifier.weight(1f).testTag("palette-$i"),
      )
      IconButton(
        onClick = { onRemove(i) },
        enabled = pattern.palette.size > PALETTE_SIZE.first,
        modifier = Modifier.testTag("palette-remove-$i"),
      ) {
        Icon(
          painterResource(Res.drawable.ic_delete),
          contentDescription = "Remove",
          modifier = Modifier.size(ROW_ICON),
        )
      }
    }
  }
  AddWood(pattern, woods) { viewModel.addPaletteEntry(it) }
}

@Composable
private fun AddWood(pattern: PatternSpec.PixelGrid, woods: Woods, onAdd: (String) -> Unit) {
  var open by remember { mutableStateOf(false) }
  Box {
    OutlinedButton(
      onClick = { open = true },
      enabled = pattern.palette.size < PALETTE_SIZE.last,
      modifier = Modifier.testTag("palette-add"),
    ) {
      Icon(
        painterResource(Res.drawable.ic_add),
        contentDescription = null,
        modifier = Modifier.size(ROW_ICON),
      )
      Text("Add wood", Modifier.padding(start = Spacing.sm))
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      speciesMenuOrder(woods)
        .filter { it.id !in pattern.palette }
        .forEach { wood ->
          DropdownMenuItem(
            text = { Text(wood.name) },
            leadingIcon = { ColorSwatch(wood.raw.base, size = SWATCH) },
            onClick = {
              open = false
              onAdd(wood.id)
            },
            modifier = Modifier.testTag("palette-add-${wood.id}"),
          )
        }
    }
  }
}

@Composable
private fun ResizeDialog(lost: Int, onConfirm: () -> Unit, onCancel: () -> Unit) {
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(if (lost == 1) "Remove 1 painted cell?" else "Remove $lost painted cells?") },
    text = { Text("The cells past the new size are dropped. You can undo this.") },
    confirmButton = {
      TextButton(onClick = onConfirm, modifier = Modifier.testTag("resize-confirm")) {
        Text("Remove")
      }
    },
    dismissButton = {
      TextButton(onClick = onCancel, modifier = Modifier.testTag("resize-cancel")) {
        Text("Cancel")
      }
    },
  )
}

/** Asks which of the other palette woods takes the cells of entry [index]. */
@Composable
private fun ReplacementDialog(
  pattern: PatternSpec.PixelGrid,
  woods: Woods,
  index: Int,
  onReplace: (Int) -> Unit,
  onCancel: () -> Unit,
) {
  fun name(i: Int) = pattern.palette[i].let { woods.byId(it)?.name ?: it }
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text("Remove ${name(index)}?") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text("Some cells are ${name(index)}. Choose the wood that takes their place.")
        pattern.palette.indices
          .filter { it != index }
          .forEach { i ->
            TextButton(
              onClick = { onReplace(i) },
              modifier = Modifier.fillMaxWidth().testTag("replace-with-$i"),
            ) {
              ColorSwatch(woods.byId(pattern.palette[i])?.raw?.base, size = SWATCH)
              Text(name(i), Modifier.weight(1f).padding(start = Spacing.sm))
            }
          }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onCancel, modifier = Modifier.testTag("replace-cancel")) {
        Text("Cancel")
      }
    },
  )
}
