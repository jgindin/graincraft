package com.jaygindin.graincraft.app.ui.shop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.components.DoneKey
import com.jaygindin.graincraft.app.ui.components.LengthField
import com.jaygindin.graincraft.app.ui.components.Typing
import com.jaygindin.graincraft.app.ui.components.commitsOnDone
import com.jaygindin.graincraft.app.ui.components.commitsTyping
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.roundToInt

/** A titled card; shop cards share one readable width rather than stretching. */
@Composable
internal fun ShopCard(title: String, content: @Composable ColumnScope.() -> Unit) {
  Card(
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(Spacing.md),
      modifier = Modifier.padding(Spacing.lg),
    ) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      content()
    }
  }
}

@Composable
internal fun Help(text: String) {
  Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
internal fun ShopLength(
  label: String,
  value: Length,
  tag: String,
  help: String?,
  allowZero: Boolean = true,
  enabled: Boolean = true,
  onChange: (Length) -> Unit,
) {
  LengthField(
    label = label,
    value = value,
    onValueChange = onChange,
    modifier = Modifier.fillMaxWidth(),
    testTag = tag,
    supportingText = help,
    allowZero = allowZero,
    enabled = enabled,
  )
}

/** A machine the user may not own: an "I have one" switch that reveals its width field. */
@Composable
internal fun OptionalLength(
  label: String,
  value: Length?,
  tag: String,
  help: String,
  defaultWidth: Length,
  onChange: (Length?) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Switch(
        checked = value != null,
        onCheckedChange = { onChange(if (it) defaultWidth else null) },
        modifier = Modifier.testTag("$tag-switch"),
      )
      Text("I have one: $label", modifier = Modifier.padding(start = Spacing.sm))
    }
    if (value == null) {
      Help(help)
    } else {
      ShopLength(label, value, tag, help, allowZero = false) { onChange(it) }
    }
  }
}

/** A 0 to 100 percentage entry for a fraction; text that is not in range is not saved. */
@Composable
internal fun PercentField(
  label: String,
  fraction: Double,
  tag: String,
  help: String,
  onChange: (Double) -> Unit,
) {
  BoundedNumberField(label, percentText(fraction), MAX_PERCENT, tag, help) {
    val entered = it / MAX_PERCENT
    if (entered != fraction) onChange(entered)
  }
}

/** A blade tilt in degrees, 0 to 45; out-of-range text is not saved. */
@Composable
internal fun DegreesField(
  label: String,
  degrees: Double,
  tag: String,
  help: String,
  onChange: (Double) -> Unit,
) {
  BoundedNumberField(label, tenthsText(degrees), MAX_DEGREES, tag, help) {
    if (it != degrees) onChange(it)
  }
}

/**
 * A number from 0 to [max], given to [onCommit] once, when the user presses Enter or leaves the
 * field. Text that is not a number in that range is flagged while it is typed and never saved.
 */
@Composable
private fun BoundedNumberField(
  label: String,
  shown: String,
  max: Double,
  tag: String,
  help: String,
  onCommit: (Double) -> Unit,
) {
  val typing = remember { Typing() }
  fun parse(text: String) = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..max }
  val invalid = typing.text?.let { parse(it) == null } ?: false
  OutlinedTextField(
    value = typing.text ?: shown,
    onValueChange = { typing.text = it },
    label = { Text(label) },
    isError = invalid,
    supportingText = { Text(if (invalid) "Enter 0 to ${tenthsText(max)}" else help) },
    singleLine = true,
    keyboardOptions = DoneKey,
    keyboardActions = commitsOnDone(typing, ::parse),
    modifier = Modifier.fillMaxWidth().testTag(tag).commitsTyping(typing, ::parse, onCommit),
  )
}

private const val MAX_PERCENT = 100.0
private const val MAX_DEGREES = 45.0
private const val TENTHS = 10.0

private fun percentText(fraction: Double): String = tenthsText(fraction * MAX_PERCENT)

private fun tenthsText(value: Double): String =
  ((value * TENTHS).roundToInt() / TENTHS).toString().removeSuffix(".0")
