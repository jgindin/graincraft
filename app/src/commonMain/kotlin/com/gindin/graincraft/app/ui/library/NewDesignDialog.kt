package com.gindin.graincraft.app.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.LengthKeys
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.editor.GRAIN_SEGMENTS
import com.gindin.graincraft.app.ui.editor.title
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternKind
import com.gindin.graincraft.core.design.modes
import com.gindin.graincraft.core.fabrication.thicknessRange
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.LengthParse
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.units.parseLength

private val LENGTH_RANGE = Length.inches(6)..Length.inches(36)
private val WIDTH_RANGE = Length.inches(4)..Length.inches(24)

private fun presetLabel(p: SizePreset, f: UnitFormatter): String =
  p.size?.let { "${f.format(it.length)} × ${f.format(it.width)} × ${f.format(it.thickness)}" }
    ?: "Custom"

/** Parses a custom size field: the length, or the reason it is not acceptable. */
private fun check(
  text: String,
  range: ClosedRange<Length>,
  f: UnitFormatter,
): Pair<Length?, String?> =
  when (val r = parseLength(text, f.unit)) {
    is LengthParse.Error -> null to r.reason
    is LengthParse.Ok ->
      if (r.length in range) r.length to null
      else null to "Use ${f.format(range.start)} to ${f.format(range.endInclusive)}"
  }

/** What the custom size's fields currently hold. */
private class CustomSize {
  var length by mutableStateOf("")
  var width by mutableStateOf("")
  var thickness by mutableStateOf("")

  fun checkLength(f: UnitFormatter) = check(length, LENGTH_RANGE, f)

  fun checkWidth(f: UnitFormatter) = check(width, WIDTH_RANGE, f)

  fun checkThickness(mode: GrainMode, f: UnitFormatter) = check(thickness, thicknessRange(mode), f)

  /** Null until all three are acceptable. */
  fun dimensions(mode: GrainMode, f: UnitFormatter): Dimensions? {
    val l = checkLength(f).first
    val w = checkWidth(f).first
    val t = checkThickness(mode, f).first
    return if (l != null && w != null && t != null) Dimensions(l, w, t) else null
  }
}

/** Asks for the name, grain, pattern and size of a new design. */
@Composable
internal fun NewDesignDialog(
  onCreate: (String, GrainMode, PatternKind, Dimensions) -> Unit,
  onDismiss: () -> Unit,
) {
  val formatter = LocalUnitFormatter.current
  var name by remember { mutableStateOf("") }
  var mode by remember { mutableStateOf(GrainMode.END_GRAIN) }
  var kind by remember { mutableStateOf(PatternKind.CHECKERBOARD) }
  // The place in the list, so a grain with other sizes keeps the choice in the same place.
  var presetIndex by remember { mutableIntStateOf(0) }
  val custom = remember { CustomSize() }

  val presets = sizePresets(mode)
  val preset = presets[presetIndex]
  val chosen = preset.size ?: custom.dimensions(mode, formatter)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("New design") },
    text = {
      ScrollingColumn(
        "new-scrollbar",
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("new-name"),
        )
        Label("Grain")
        GrainPicker(mode) {
          mode = it
          // Stripes can be built in every grain; a pattern the new grain can't make gives way.
          if (it !in kind.modes) kind = PatternKind.STRIPES
        }
        Label("Pattern")
        PatternPicker(kind, mode) { kind = it }
        Label("Size")
        SizePicker(presets, preset, formatter) { presetIndex = presets.indexOf(it) }
        if (preset.size == null) {
          CustomSizeFields(custom, mode, formatter)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { chosen?.let { onCreate(name, mode, kind, it) } },
        enabled = name.isNotBlank() && chosen != null,
        modifier = Modifier.testTag("new-create"),
      ) {
        Text("Create")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("new-cancel")) { Text("Cancel") }
    },
  )
}

@Composable
private fun Label(text: String) {
  Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun CustomSizeFields(size: CustomSize, mode: GrainMode, f: UnitFormatter) {
  Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    val each = Modifier.weight(1f)
    val lengthError = size.checkLength(f).second
    val widthError = size.checkWidth(f).second
    val thicknessError = size.checkThickness(mode, f).second
    SizeField("Length", size.length, { size.length = it }, lengthError, each, "new-custom-length")
    SizeField("Width", size.width, { size.width = it }, widthError, each, "new-custom-width")
    SizeField(
      "Thickness",
      size.thickness,
      { size.thickness = it },
      thicknessError,
      each,
      "new-custom-thickness",
    )
  }
}

@Composable
private fun SizeField(
  label: String,
  value: String,
  onChange: (String) -> Unit,
  error: String?,
  modifier: Modifier,
  tag: String,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(label) },
    singleLine = true,
    isError = value.isNotEmpty() && error != null,
    supportingText = { if (value.isNotEmpty() && error != null) Text(error) },
    keyboardOptions = LengthKeys,
    modifier = modifier.testTag(tag),
  )
}

@OptIn(ExperimentalMaterial3Api::class) // SegmentedButton is still experimental in Material 3
@Composable
private fun GrainPicker(mode: GrainMode, onPick: (GrainMode) -> Unit) {
  SingleChoiceSegmentedButtonRow {
    GRAIN_SEGMENTS.forEachIndexed { i, segment ->
      SegmentedButton(
        selected = mode == segment.mode,
        onClick = { onPick(segment.mode) },
        shape = SegmentedButtonDefaults.itemShape(i, GRAIN_SEGMENTS.size),
        modifier = Modifier.testTag("new-grain-${segment.tag}"),
      ) {
        Text(segment.label)
      }
    }
  }
}

// The chips wrap onto another line when they outgrow the dialog's width.
@OptIn(ExperimentalLayoutApi::class) // FlowRow is still experimental in Compose foundation
@Composable
private fun PatternPicker(kind: PatternKind, mode: GrainMode, onPick: (PatternKind) -> Unit) {
  FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    PatternKind.entries.forEach { k ->
      FilterChip(
        selected = kind == k,
        onClick = { onPick(k) },
        enabled = mode in k.modes,
        label = { Text(k.title) },
        modifier = Modifier.testTag("new-pattern-${k.name.lowercase()}"),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class) // FlowRow is still experimental in Compose foundation
@Composable
private fun SizePicker(
  presets: List<SizePreset>,
  selected: SizePreset,
  formatter: UnitFormatter,
  onPick: (SizePreset) -> Unit,
) {
  FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    presets.forEach { p ->
      FilterChip(
        selected = selected === p,
        onClick = { onPick(p) },
        label = { Text(presetLabel(p, formatter)) },
        modifier = Modifier.testTag("new-size-${p.tag}"),
      )
    }
  }
}
