package com.gindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.LengthField
import com.gindin.graincraft.app.ui.components.Typing
import com.gindin.graincraft.app.ui.components.WholeNumberKeys
import com.gindin.graincraft.app.ui.components.commitsOnDone
import com.gindin.graincraft.app.ui.components.commitsTyping
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.compile.message
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.fabrication.CompileError
import com.gindin.graincraft.core.fabrication.chevronStripsBuild
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.wood.Woods
import kotlin.math.roundToInt

/** The angles a chevron's stripes are cut at, in whole degrees. */
private const val MIN_ANGLE = 30
private const val MAX_ANGLE = 60

/**
 * The whole degree a slider [value] stands for. A drag's value is a float computed from the track
 * position, so it can fall just under a whole degree and must round, not truncate.
 */
internal fun sliderDegrees(value: Float): Int = value.roundToInt()

/** The slider's steps between its two ends, one per degree. */
private const val ANGLE_STEPS = MAX_ANGLE - MIN_ANGLE - 1

private val ANGLE_FIELD = 112.dp

/**
 * A chevron's stripe list as the stripes board has it (strips with a wood and a width, Add strip
 * and the presets, which size strips to the column), Suggest woods, the column width and the stripe
 * angle as a field with a slider. A value the compiler refuses shows why under its field.
 */
@Composable
internal fun ChevronParams(
  pattern: PatternSpec.Chevron,
  grainMode: GrainMode,
  woods: Woods,
  errors: List<CompileError>,
  shop: ShopProfile,
  suggest: @Composable () -> Unit,
  update: PartUpdate<PatternSpec.Chevron>,
) {
  val formatter = LocalUnitFormatter.current
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    StripListBody(
      pattern.strips,
      grainMode,
      pattern.targetColumn,
      woods,
      update.part<PatternSpec.Chevron, List<Strip>> { p, f -> p.copy(strips = f(p.strips)) },
      presetsFit = { chevronStripsBuild(it, pattern.angleDegrees, shop) },
    )
    errors
      .filter {
        it is CompileError.StripeCount ||
          it is CompileError.NonPositiveWidth ||
          it is CompileError.StripOutOfRange
      }
      .forEach {
        Text(
          it.message(formatter),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag("chevron-strips-error"),
        )
      }
    suggest()
    LengthField(
      label = "Column width",
      value = pattern.targetColumn,
      onValueChange = { l -> update { it.copy(targetColumn = l) } },
      testTag = "chevron-column",
      supportingText =
        errors
          .firstOrNull { it is CompileError.OutOfRange && it.field == "targetColumn" }
          ?.message(formatter) ?: "Columns are adjusted slightly to fit the board",
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )
    AngleControls(
      pattern.angleDegrees,
      errors.firstNotNullOfOrNull { it as? CompileError.AngleOutOfRange }?.message(formatter),
      onType = { degrees -> update { it.copy(angleDegrees = degrees) } },
      onSlide = { degrees -> update.update("chevron-angle") { it.copy(angleDegrees = degrees) } },
    )
  }
}

/**
 * The angle as a whole number of degrees in a field and on a slider from 30° to 60°; each follows
 * the other. The field takes any whole number, so a value outside the range shows [problem] and the
 * slider rests at its nearest end.
 *
 * @param onType takes an angle from the field, once, when it is entered.
 * @param onSlide takes each angle a drag of the slider passes.
 */
@Composable
private fun AngleControls(
  degrees: Int,
  problem: String?,
  onType: (Int) -> Unit,
  onSlide: (Int) -> Unit,
) {
  val typing = remember { Typing() }
  fun parse(text: String) = text.trim().toIntOrNull()
  // An angle from the slider replaces one still being typed.
  LaunchedEffect(degrees) { typing.text = null }
  val notNumber = typing.text?.let { parse(it) == null } ?: false
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(Spacing.md),
      verticalAlignment = Alignment.Top,
    ) {
      OutlinedTextField(
        value = typing.text ?: degrees.toString(),
        onValueChange = { typing.text = it },
        label = { Text("Angle (°)") },
        singleLine = true,
        isError = problem != null || notNumber,
        keyboardOptions = WholeNumberKeys,
        keyboardActions = commitsOnDone(typing, ::parse),
        modifier =
          Modifier.width(ANGLE_FIELD)
            .testTag("chevron-angle")
            .commitsTyping(typing, ::parse, onType),
      )
      Slider(
        value = degrees.coerceIn(MIN_ANGLE, MAX_ANGLE).toFloat(),
        onValueChange = { onSlide(sliderDegrees(it)) },
        valueRange = MIN_ANGLE.toFloat()..MAX_ANGLE.toFloat(),
        steps = ANGLE_STEPS,
        modifier = Modifier.weight(1f).testTag("chevron-angle-slider"),
      )
    }
    val message = if (notNumber) "Enter a whole number of degrees" else problem
    Text(
      message ?: "A shallower angle makes longer, flatter V's",
      style = MaterialTheme.typography.bodySmall,
      color =
        if (message != null) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.testTag("chevron-angle-message"),
    )
  }
}
