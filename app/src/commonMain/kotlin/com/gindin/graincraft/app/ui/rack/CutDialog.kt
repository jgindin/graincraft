package com.gindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.FormDialog
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LabelledLeftovers
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.fitsIn
import com.gindin.graincraft.core.stock.stockThickness
import com.gindin.graincraft.core.stock.stripLetters
import com.gindin.graincraft.core.stock.text
import com.gindin.graincraft.core.stock.thicknessLength
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_add
import graincraft.app.generated.resources.ic_delete
import org.jetbrains.compose.resources.painterResource

/** What Material asks for, so that a finger in the shop doesn't untick the strip beside. */
private val TOUCH_HEIGHT = 48.dp

private const val TOO_BIG = "A leftover can't be bigger than the piece it was cut from."

/**
 * A part of the piece beside the marked one.
 *
 * @property planned whether the plan leaves it. Such a one is unticked where it isn't kept, and one
 *   the owner added is removed.
 */
internal class CutLeftover(size: PieceSize, val planned: Boolean = false, kept: Boolean = true) {
  val form = PieceForm(PieceDraft(size = size))
  var kept by mutableStateOf(kept)
}

/** A strip that was to come out of the piece, and whether it is [good]. */
internal class CutStrip(val strip: StripNeed) {
  var good by mutableStateOf(true)
}

/**
 * What the Cut dialog holds: the marked piece's new size, or used up, and the other leftovers.
 *
 * @param planned what the board's plan leaves of the piece, which fills in the form. What the
 *   cutting steps give a label is kept. Null for a cut that no board planned.
 * @param strips those the plan takes from it.
 * @param stock how thick the piece counts in the shop, which nothing cut from it may exceed.
 */
internal class CutForm(
  val piece: StockPiece,
  planned: LabelledLeftovers? = null,
  strips: List<StripNeed> = emptyList(),
  private val stock: Length = piece.size.thicknessLength(),
) {
  val forBoard = planned != null
  var usedUp by mutableStateOf(planned != null && planned.end == null)

  // Where the plan leaves no end there is no length to start from, and a made up one could be
  // saved.
  val marked =
    PieceForm(
      PieceDraft(
        size =
          if (planned == null) piece.size
          else planned.sizes.end ?: piece.size.copy(length = Length.ZERO),
      ),
    )
  val leftovers =
    planned
      ?.let { it.sizes.edges.zip(it.edges) }
      .orEmpty()
      .mapNotNull { (size, label) ->
        size?.let { CutLeftover(it, planned = true, kept = label != null) }
      }
      .toMutableStateList()
  val strips = strips.map(::CutStrip)

  /** The leftovers that go in the list, in the order they get their labels. */
  val kept: List<CutLeftover>
    get() = leftovers.filter { it.kept }

  fun addLeftover() {
    leftovers += CutLeftover(piece.size)
  }

  fun fits(form: PieceForm): Boolean = form.size.fitsIn(piece.size, stock)

  private fun valid(form: PieceForm) = form.sizeErrors.isEmpty() && fits(form)

  /** True when the form records a cut that the rack accepts. */
  val canSave: Boolean
    get() {
      val markedOk = usedUp || valid(marked)
      val changed = usedUp || marked.size != piece.size || kept.isNotEmpty()
      return markedOk && changed && kept.all { valid(it.form) }
    }

  fun recorded() =
    RecordedCuts(
      if (usedUp) null else marked.size,
      kept.map { it.form.size },
      strips.filter { !it.good }.map { it.strip.id }.toSet(),
      stock,
    )
}

/**
 * Records what is left after cutting [piece] outside the app: the piece that keeps the pencil mark
 * (its new size, or used up) and any other leftovers, which become its children.
 */
@Composable
internal fun CutDialog(
  piece: StockPiece,
  profile: ShopProfile,
  changes: RackChanges,
  onDismiss: () -> Unit,
) {
  val form = remember(piece.id) { CutForm(piece, stock = piece.size.stockThickness(profile)) }
  CutFormDialog(
    title = "Cut ${piece.label}",
    form = form,
    label = piece.label,
    labels = emptyList(),
    onSave = {
      val cuts = form.recorded()
      changes.update { it.cut(piece.id, cuts, changes.newId, changes.now()) }
      onDismiss()
    },
    onDismiss = onDismiss,
  )
}

/**
 * The [form] of a cut, for a piece no board holds and for one of a board's.
 *
 * @param label the piece's own.
 * @param labels those the leftovers that are kept will get, in their order, or none to only number
 *   them.
 */
@Composable
internal fun CutFormDialog(
  title: String,
  form: CutForm,
  label: PieceLabel,
  labels: List<PieceLabel>,
  onSave: () -> Unit,
  onDismiss: () -> Unit,
) {
  val f = LocalUnitFormatter.current
  FormDialog(
    title = title,
    maxWidth = 640.dp,
    dismissLabel = "Cancel",
    dismissTag = "cut-cancel",
    onDismiss = onDismiss,
    confirm = {
      Button(
        enabled = form.canSave,
        onClick = onSave,
        modifier = Modifier.testTag("cut-save"),
      ) {
        Text("Save")
      }
    },
  ) {
    ScrollingColumn("cut-scrollbar", verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
      Text("What is left of $label, ${form.piece.size.text(f)}.")
      SizeHint()
      MarkedPiece(form, label)
      val labelOf = form.kept.zip(labels).toMap()
      form.leftovers.forEachIndexed { i, leftover ->
        Leftover(form, i, leftover, labelOf[leftover])
      }
      TextButton(
        onClick = form::addLeftover,
        modifier = Modifier.testTag("cut-add-leftover"),
      ) {
        Icon(painterResource(Res.drawable.ic_add), contentDescription = null)
        Text("Add a leftover", modifier = Modifier.padding(start = Spacing.sm))
      }
      if (form.strips.isNotEmpty()) Strips(form.strips)
    }
  }
}

@Composable
private fun MarkedPiece(form: CutForm, label: PieceLabel) {
  val which = if (form.forBoard) "The end left over" else "The piece with the pencil mark"
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Text("$which, $label", style = MaterialTheme.typography.titleSmall)
    Tick(form.usedUp, "cut-used-up", { form.usedUp = it }) { Text("Used up") }
    if (!form.usedUp) {
      PieceSizeFields(form.marked, verdict = null, tags = "cut-marked", showHint = false)
      TooBig(form, form.marked)
    }
  }
}

/** A checkbox whose whole row toggles it, label included, high enough for a finger. */
@Composable
private fun Tick(
  on: Boolean,
  tag: String,
  onChange: (Boolean) -> Unit,
  label: @Composable () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = TOUCH_HEIGHT)
        .toggleable(value = on, role = Role.Checkbox, onValueChange = onChange)
        .testTag(tag),
  ) {
    Checkbox(checked = on, onCheckedChange = null)
    label()
  }
}

@Composable
private fun Leftover(form: CutForm, index: Int, leftover: CutLeftover, label: PieceLabel?) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    if (leftover.planned) {
      PlannedLeftover(index, leftover, label)
    } else {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          label?.toString() ?: "Leftover ${index + 1}",
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.weight(1f).testTag("cut-label-$index"),
        )
        IconButton(
          onClick = { form.leftovers.removeAt(index) },
          modifier = Modifier.testTag("cut-remove-leftover-$index"),
        ) {
          Icon(painterResource(Res.drawable.ic_delete), contentDescription = "Remove leftover")
        }
      }
    }
    if (leftover.kept) {
      PieceSizeFields(
        leftover.form,
        verdict = null,
        tags = "cut-leftover-$index",
        showHint = false,
      )
      TooBig(form, leftover.form)
    }
  }
}

/** One that isn't kept still says its size, by which it is found among what was sawn. */
@Composable
private fun PlannedLeftover(index: Int, leftover: CutLeftover, label: PieceLabel?) {
  val f = LocalUnitFormatter.current
  Tick(
    leftover.kept,
    "cut-keep-$index",
    { leftover.kept = it },
  ) {
    Text(
      label?.toString() ?: "Not kept: ${leftover.form.size.text(f)}",
      style = MaterialTheme.typography.titleSmall,
    )
  }
}

/**
 * The strips by their letters in the cutting diagram, with their sizes as the cut list has them.
 */
@Composable
private fun Strips(strips: List<CutStrip>) {
  val f = LocalUnitFormatter.current
  Column {
    Text("Strips you got from it", style = MaterialTheme.typography.titleSmall)
    Text(
      "Untick a spoiled strip to plan it again.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    strips.forEach { cut ->
      val strip = cut.strip
      Tick(
        cut.good,
        "cut-strip-${strip.id}",
        { cut.good = it },
      ) {
        Text(stripLetters(strip.id), style = MaterialTheme.typography.bodyLarge)
        Text(
          sizeText(strip, f),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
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

/** As the cut list writes it, a bevelled blank's true size included. */
private fun sizeText(strip: StripNeed, f: UnitFormatter): String {
  fun across(length: Length) =
    if (strip.bevel != null) f.formatPrecise(length) else f.formatFine(length)
  return "${across(strip.width)} × ${across(strip.height)} × ${f.format(strip.length)}"
}
