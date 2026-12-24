package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.stock.StockPiece
import com.jaygindin.graincraft.core.stock.fitsIn
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_add
import graincraft.app.generated.resources.ic_delete
import org.jetbrains.compose.resources.painterResource

private const val TOO_BIG = "A leftover can't be bigger than the piece it was cut from."

/** What the Cut dialog holds: the marked piece's new size, or used up, and the other leftovers. */
internal class CutForm(val piece: StockPiece) {
  var usedUp by mutableStateOf(false)
  val marked = PieceForm(PieceDraft(size = piece.size))
  val leftovers = mutableStateListOf<PieceForm>()

  fun addLeftover() {
    leftovers += PieceForm(PieceDraft(size = piece.size))
  }

  fun fits(form: PieceForm): Boolean = form.size.fitsIn(piece.size)

  private fun valid(form: PieceForm) = form.sizeErrors.isEmpty() && fits(form)

  /** True when the form records a cut that the rack accepts. */
  val canSave: Boolean
    get() {
      val markedOk = usedUp || valid(marked)
      val changed = usedUp || marked.size != piece.size || leftovers.isNotEmpty()
      return markedOk && changed && leftovers.all(::valid)
    }
}

/**
 * Records what is left after cutting [CutForm.piece] outside the app: the piece that keeps the
 * pencil mark (its new size, or used up) and any other leftovers, which become its children.
 */
@Composable
internal fun CutDialog(piece: StockPiece, changes: RackChanges, onDismiss: () -> Unit) {
  val form = remember(piece.id) { CutForm(piece) }
  val f = LocalUnitFormatter.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Cut ${piece.label}") },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        modifier = Modifier.verticalScroll(rememberScrollState()),
      ) {
        Text("What is left of ${piece.label}, ${piece.size.text(f)}.")
        SizeHint()
        MarkedPiece(form)
        form.leftovers.forEachIndexed { i, leftover -> Leftover(form, i, leftover) }
        TextButton(
          onClick = form::addLeftover,
          modifier = Modifier.testTag("cut-add-leftover"),
        ) {
          Icon(painterResource(Res.drawable.ic_add), contentDescription = null)
          Text("Add a leftover", modifier = Modifier.padding(start = Spacing.sm))
        }
      }
    },
    confirmButton = {
      Button(
        enabled = form.canSave,
        onClick = {
          val marked = if (form.usedUp) null else form.marked.size
          val leftovers = form.leftovers.map { it.size }
          changes.update { it.cut(piece.id, marked, leftovers, changes.newId, changes.now()) }
          onDismiss()
        },
        modifier = Modifier.testTag("cut-save"),
      ) {
        Text("Save")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    properties = DialogProperties(usePlatformDefaultWidth = false),
    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
  )
}

@Composable
private fun MarkedPiece(form: CutForm) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Text(
      "The piece with the pencil mark, ${form.piece.label}",
      style = MaterialTheme.typography.titleSmall,
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier.toggleable(
            value = form.usedUp,
            role = Role.Checkbox,
            onValueChange = { form.usedUp = it },
          )
          .testTag("cut-used-up"),
    ) {
      Checkbox(checked = form.usedUp, onCheckedChange = null)
      Text("Used up", modifier = Modifier.padding(start = Spacing.sm))
    }
    if (!form.usedUp) {
      PieceSizeFields(form.marked, verdict = null, tags = "cut-marked", showHint = false)
      TooBig(form, form.marked)
    }
  }
}

@Composable
private fun Leftover(form: CutForm, index: Int, leftover: PieceForm) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        "Leftover ${index + 1}",
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.weight(1f),
      )
      IconButton(
        onClick = { form.leftovers.removeAt(index) },
        modifier = Modifier.testTag("cut-remove-leftover-$index"),
      ) {
        Icon(painterResource(Res.drawable.ic_delete), contentDescription = "Remove leftover")
      }
    }
    PieceSizeFields(leftover, verdict = null, tags = "cut-leftover-$index", showHint = false)
    TooBig(form, leftover)
  }
}

@Composable
private fun TooBig(form: CutForm, piece: PieceForm) {
  if (piece.sizeErrors.isEmpty() && !form.fits(piece)) {
    Text(
      TOO_BIG,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.error,
    )
  }
}
