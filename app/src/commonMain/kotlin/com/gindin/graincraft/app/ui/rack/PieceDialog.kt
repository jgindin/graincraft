package com.gindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.components.DecimalKeys
import com.gindin.graincraft.app.ui.components.FormDialog
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.components.WholeNumberKeys
import com.gindin.graincraft.app.ui.editor.SpeciesDropdown
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.NewPiece
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.WoodCodes
import com.gindin.graincraft.core.stock.loseClaims
import com.gindin.graincraft.core.stock.releaseMisfits

/** Adding pieces from a draft, or editing one piece; a piece's wood and label never change. */
internal sealed interface PieceDialogMode {
  data class Add(val draft: PieceDraft) : PieceDialogMode

  data class Edit(val piece: StockPiece) : PieceDialogMode
}

/** How a dialog changes the rack: through the view model, which saves each change. */
internal class RackChanges(
  val update: ((Rack) -> Rack) -> Unit,
  val now: () -> Long,
  val newId: () -> String,
) {
  /** Takes a piece out of the rack. A board that holds it gives it up, and says why. */
  fun remove(pieceId: String, reason: RemovalReason, note: String = "") = update {
    it.loseClaims(pieceId, LostReason.REMOVED).remove(pieceId, reason, note.trim(), now())
  }
}

/** What a piece's details can do with it. */
internal class PieceActions(
  val onEdit: () -> Unit,
  val onCut: () -> Unit,
  val onRemove: () -> Unit,
  val onRestore: () -> Unit,
  val onKeepAnyway: (Boolean) -> Unit,
  val onLeftoversChecked: () -> Unit,
  val onOpenBoard: (String) -> Unit,
  val onRelease: () -> Unit,
  val onStopBoard: (String) -> Unit,
)

/**
 * Adds one or more pieces alike, or edits one. A custom wood's first piece asks for its code,
 * proposed from its name; **Add another** adds and keeps every field as typed.
 */
@Composable
internal fun PieceDialog(
  state: RackUiState.Ready,
  mode: PieceDialogMode,
  changes: RackChanges,
  onDismiss: () -> Unit,
) {
  val editing = (mode as? PieceDialogMode.Edit)?.piece
  val form =
    remember(mode) {
      PieceForm(
        when (mode) {
          is PieceDialogMode.Add -> mode.draft
          is PieceDialogMode.Edit -> mode.piece.draft()
        },
      )
    }
  val entry = PieceEntry(form, state.rack, state.woods.byId(form.woodId)?.name)
  FormDialog(
    title = editing?.let { "Edit ${it.label}" } ?: "Add to Lumber",
    maxWidth = 640.dp,
    dismissLabel = "Cancel",
    dismissTag = "piece-cancel",
    onDismiss = onDismiss,
    confirm = {
      if (editing != null) {
        Button(
          enabled = entry.valid(adding = false),
          onClick = {
            // A board that holds it finds out at once if its strips no longer fit.
            changes.update {
              form.saveInto(it, editing).releaseMisfits(editing.id, state.profile)
            }
            onDismiss()
          },
          modifier = Modifier.testTag("piece-save"),
        ) {
          Text("Save")
        }
      } else {
        AddButtons(entry, changes, onAdded = onDismiss)
      }
    },
  ) {
    PieceFields(state, form, entry, adding = editing == null)
  }
}

/** Changes only what the owner did, so what a sync brought meanwhile stays. */
private fun PieceForm.saveInto(rack: Rack, opened: StockPiece): Rack {
  val now = rack.pieces.single { it.id == opened.id }
  return rack.edit(
    opened.id,
    if (size == opened.size) now.size else size,
    if (location == opened.location) now.location else location,
    if (priceHundredths == opened.pricePerBoardFoot) now.pricePerBoardFoot else priceHundredths,
    if (note == opened.note) now.note else note,
  )
}

private fun StockPiece.draft() = PieceDraft(woodId, size, location, pricePerBoardFoot, note)

/** What the form adds up to: its code, the labels Add would hand out, and whether it can. */
internal class PieceEntry(val form: PieceForm, private val rack: Rack, woodName: String?) {
  private val existingCode = rack.codeFor(form.woodId)

  /** True when the wood is custom and no piece has given it a code yet. */
  val needsCode = form.woodId.isNotEmpty() && existingCode == null

  val proposedCode: String =
    woodName?.let { WoodCodes.propose(it, rack.codes.values.toSet()) } ?: ""

  val code: String = existingCode ?: (form.code ?: proposedCode).trim().uppercase()

  val codeError: String? =
    when {
      !needsCode -> null
      !WoodCodes.isValidCustom(code) -> "Two or four letters"
      rack.codes.any { (id, c) -> c == code && id != form.woodId } ->
        "Another wood in the rack has this code"
      else -> null
    }

  fun valid(adding: Boolean): Boolean =
    form.woodId.isNotEmpty() &&
      form.sizeErrors.isEmpty() &&
      form.priceError == null &&
      (!adding || (form.countError == null && codeError == null))

  /** The labels Add hands out, or none while it can't add. */
  fun labels(): List<PieceLabel> =
    if (valid(adding = true)) rack.nextLabels(code, form.countValue ?: 1) else emptyList()

  /** The change Add makes: the code first, for a custom wood's first piece. */
  fun add(changes: RackChanges): (Rack) -> Rack = { rack ->
    val coded = if (needsCode) rack.withCustomCode(form.woodId, code) else rack
    val piece =
      NewPiece(form.woodId, form.size, form.location.trim(), form.priceHundredths, form.note.trim())
    coded.add(piece, form.countValue ?: 1, changes.newId, changes.now())
  }
}

@Composable
private fun AddButtons(entry: PieceEntry, changes: RackChanges, onAdded: () -> Unit) {
  val labels = entry.labels()
  val text =
    when (labels.size) {
      0 -> "Add"
      1 -> "Adds ${labels[0]}"
      else -> "Adds ${labels.first()} to ${labels.last()}"
    }
  Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    OutlinedButton(
      enabled = labels.isNotEmpty(),
      onClick = { changes.update(entry.add(changes)) },
      modifier = Modifier.testTag("piece-add-another"),
    ) {
      Text("Add another")
    }
    Button(
      enabled = labels.isNotEmpty(),
      onClick = {
        changes.update(entry.add(changes))
        onAdded()
      },
      modifier = Modifier.testTag("piece-add"),
    ) {
      Text(text)
    }
  }
}

@Composable
private fun PieceFields(
  state: RackUiState.Ready,
  form: PieceForm,
  entry: PieceEntry,
  adding: Boolean,
) {
  ScrollingColumn(
    "piece-fields-scrollbar",
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
  ) {
    SpeciesDropdown(
      "Wood",
      state.woods,
      form.woodId,
      grainMode = null,
      tag = "piece-wood",
      modifier = Modifier.fillMaxWidth(),
      enabled = adding,
    ) {
      form.woodId = it
      form.code = null
    }
    if (adding && entry.needsCode) {
      TextEntry("Code", entry.code, "piece-code", entry.codeError) { form.code = it }
    }
    PieceSizeFields(
      form,
      VerdictInputs(state.woods.byId(form.woodId), state.profile, warningsOnly = true),
    )
    if (adding)
      TextEntry("How many", form.count, "piece-count", form.countError, WholeNumberKeys) {
        form.count = it
      }
    LocationField(form.location, state.rack.locations()) { form.location = it }
    PriceField(form)
    TextEntry("Note", form.note, "piece-note") { form.note = it }
  }
}

@Composable
internal fun PriceField(form: PieceForm) {
  // Told when the focus leaves the field inside it.
  Box(Modifier.onFocusChanged { if (!it.hasFocus) form.finishPrice() }) {
    TextEntry(
      "Price per BF",
      form.price,
      "piece-price",
      form.priceError,
      DecimalKeys,
      form::typePrice,
    )
  }
}

@Composable
internal fun TextEntry(
  label: String,
  value: String,
  tag: String,
  error: String? = null,
  keyboard: KeyboardOptions = KeyboardOptions.Default,
  onChange: (String) -> Unit,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(label) },
    singleLine = true,
    isError = error != null,
    supportingText = error?.let { { Text(it) } },
    keyboardOptions = keyboard,
    modifier = Modifier.fillMaxWidth().testTag(tag),
  )
}
