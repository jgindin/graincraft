package com.gindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.LengthField
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.PieceCheck
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.SizeError
import com.gindin.graincraft.core.stock.Verdict
import com.gindin.graincraft.core.stock.bound
import com.gindin.graincraft.core.stock.checkPiece
import com.gindin.graincraft.core.stock.errors
import com.gindin.graincraft.core.stock.headline
import com.gindin.graincraft.core.stock.lines
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.WoodSpecies

private const val MOST_AT_ONCE = 50
private val PRICE = Regex("""\d+(\.\d{0,2})?|\.\d{1,2}""")
private val TOO_MANY_DECIMALS = Regex("""\s*\d*\.\d{3,}\s*""")

/** Hundredths. Far above any lumber, and a rack full of it still adds up in a Long. */
private const val DEAREST = 99_999_999_999
private const val CENTS = 100

/** What a dialog starts with: a piece's wood, size and the rest, or an empty entry. */
internal data class PieceDraft(
  val woodId: String = "",
  val size: PieceSize =
    PieceSize(PieceThickness.Rough(Nominal.FOUR_QUARTER), Length.ZERO, Length.ZERO),
  val location: String = "",
  val price: Long? = null,
  val note: String = "",
)

/** What the piece dialogs' fields hold while they are open. */
internal class PieceForm(draft: PieceDraft) {
  var woodId by mutableStateOf(draft.woodId)
  var rough by mutableStateOf(draft.size.thickness is PieceThickness.Rough)
  var grade by
    mutableStateOf((draft.size.thickness as? PieceThickness.Rough)?.nominal ?: Nominal.FOUR_QUARTER)
  var thickness by
    mutableStateOf((draft.size.thickness as? PieceThickness.Surfaced)?.thickness ?: Length.ZERO)
  var width by mutableStateOf(draft.size.width)
  var length by mutableStateOf(draft.size.length)
  var count by mutableStateOf("1")
  var location by mutableStateOf(draft.location)
  var price by mutableStateOf(draft.price?.let(::formatMoney) ?: "")
  var note by mutableStateOf(draft.note)

  /** The custom code typed for a wood's first piece, or null while the proposal stands. */
  var code by mutableStateOf<String?>(null)

  val size: PieceSize
    get() =
      PieceSize(
        if (rough) PieceThickness.Rough(grade) else PieceThickness.Surfaced(thickness),
        width,
        length,
      )

  val sizeErrors: Map<String, SizeError>
    get() = size.errors()

  /** Hundredths, or null when no price is typed or it can't be used. */
  val priceHundredths: Long?
    get() = price.trim().takeIf { PRICE.matches(it) }?.let(::hundredths)

  val priceError: String?
    get() =
      when {
        price.isBlank() || priceHundredths != null -> null
        PRICE.matches(price.trim()) -> "At most ${formatMoney(DEAREST)}"
        else -> "A price like 9.50"
      }

  /** Takes [text] as the price, unless it has a third digit after the point. */
  fun typePrice(text: String) {
    if (!TOO_MANY_DECIMALS.matches(text)) price = text
  }

  /** Writes the price with both decimals, so `9` becomes `9.00`. */
  fun finishPrice() {
    priceHundredths?.let { price = formatMoney(it) }
  }

  val countValue: Int?
    get() = count.trim().toIntOrNull()?.takeIf { it in 1..MOST_AT_ONCE }

  val countError: String?
    get() = if (countValue == null) "1 to $MOST_AT_ONCE" else null

  fun draft() = PieceDraft(woodId, size, location, priceHundredths, note)
}

/** Null when the price is above [DEAREST]. */
private fun hundredths(text: String): Long? {
  val (whole, fraction) = (text.split('.') + "").let { it[0] to it[1] }
  return whole
    .ifEmpty { "0" }
    .toLongOrNull()
    ?.takeIf { it <= DEAREST / CENTS }
    ?.let { it * CENTS + fraction.padEnd(2, '0').toLong() }
}

/**
 * The live verdict's inputs, for the fields that show one.
 *
 * @param warningsOnly shows the verdict only when the piece is not worth keeping, for Add and Edit,
 *   where what a good piece is good for would only push the rest of the form down.
 */
internal class VerdictInputs(
  val wood: WoodSpecies?,
  val profile: ShopProfile,
  val warningsOnly: Boolean = false,
)

/**
 * Rough or surfaced, the grade or thickness, width and length, and the live keep-or-toss verdict
 * when [verdict] is given, as Add, Edit, Check a piece and Cut share them. Test tags are
 * `<tags>-rough`, `<tags>-thickness` and so on.
 */
@Composable
internal fun PieceSizeFields(
  form: PieceForm,
  verdict: VerdictInputs?,
  tags: String = "piece",
  showHint: Boolean = true,
) {
  val f = LocalUnitFormatter.current
  val errors = form.sizeErrors
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    RoughOrSurfaced(form, tags)
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
      val third = Modifier.weight(1f)
      if (form.rough) {
        GradeDropdown(form.grade, { form.grade = it }, third, tags)
      } else {
        LengthField(
          "Thickness",
          form.thickness,
          { form.thickness = it },
          modifier = third,
          testTag = "$tags-thickness",
          blankWhenZero = true,
          live = true,
          supportingText = errorText(errors["thickness"], form.thickness, f),
        )
      }
      LengthField(
        "Width",
        form.width,
        { form.width = it },
        modifier = third,
        testTag = "$tags-width",
        blankWhenZero = true,
        live = true,
        supportingText = errorText(errors["width"], form.width, f),
      )
      LengthField(
        "Length",
        form.length,
        { form.length = it },
        modifier = third,
        testTag = "$tags-length",
        blankWhenZero = true,
        live = true,
        supportingText = errorText(errors["length"], form.length, f),
      )
    }
    if (showHint) SizeHint()
    if (verdict != null && errors.isEmpty()) {
      val check = checkPiece(form.size, verdict.wood, verdict.profile)
      if (!verdict.warningsOnly || check.verdict != Verdict.WORTH_KEEPING) {
        LiveVerdict(check, verdict.wood, f)
      }
    }
  }
}

/** Which side is which, since that decides edge grain from face grain. */
@Composable
internal fun SizeHint() {
  Text(
    "Thickness is between the wide faces, width between the edges.",
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** A bound the value breaks, unless the field is still empty. */
private fun errorText(error: SizeError?, value: Length, f: UnitFormatter): String? =
  when {
    error == null || value <= Length.ZERO -> null
    error == SizeError.TOO_SMALL -> "At least ${f.format(error.bound)}"
    else -> "At most ${f.format(error.bound)}"
  }

@Composable
private fun RoughOrSurfaced(form: PieceForm, tags: String) {
  val options = listOf(true to "Rough", false to "Surfaced")
  SingleChoiceSegmentedButtonRow {
    options.forEachIndexed { index, (rough, text) ->
      SegmentedButton(
        selected = form.rough == rough,
        onClick = { form.rough = rough },
        shape = SegmentedButtonDefaults.itemShape(index, options.size),
        label = { Text(text) },
        modifier = Modifier.testTag(if (rough) "$tags-rough" else "$tags-surfaced"),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class) // ExposedDropdownMenuBox is still experimental
@Composable
private fun GradeDropdown(
  selected: Nominal,
  onSelect: (Nominal) -> Unit,
  modifier: Modifier,
  tags: String,
) {
  var open by remember { mutableStateOf(false) }
  fun text(n: Nominal) = "${n.quarters}/4"
  ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
    OutlinedTextField(
      value = text(selected),
      onValueChange = {},
      readOnly = true,
      label = { Text("Grade") },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
      modifier =
        Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
          .fillMaxWidth()
          .testTag("$tags-grade"),
    )
    ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      Nominal.entries.forEach { n ->
        DropdownMenuItem(
          text = { Text(text(n)) },
          onClick = {
            onSelect(n)
            open = false
          },
          modifier = Modifier.testTag("$tags-grade-${n.name}"),
        )
      }
    }
  }
}

@Composable
private fun LiveVerdict(check: PieceCheck, wood: WoodSpecies?, f: UnitFormatter) {
  Column(modifier = Modifier.testTag("piece-verdict")) {
    Text(check.headline(f), style = MaterialTheme.typography.titleSmall)
    check.lines(wood?.name, f).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
  }
}
