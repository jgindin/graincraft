package com.gindin.graincraft.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.data.AppSettings
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.app.ui.theme.ThemeChoice
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.LengthUnit

private const val PRIVACY_POLICY = "https://graincraft-studio.com/privacy.html"

// Shows a difference between every units and precision choice: 1-9/16", 1-17/32" and 38.9 mm.
private val EXAMPLE_LENGTH = Length.inches(1, 17, 32)

/**
 * Units, fraction precision, theme, where the data lives, and About.
 *
 * @param version the app version for About.
 * @param onOpenPage opens a web page in the browser.
 * @param storage the storage card, which has a life of its own.
 */
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  version: String,
  onOpenPage: (String) -> Unit,
  storage: @Composable () -> Unit,
) {
  val settings by viewModel.settings.collectAsState()
  SettingsContent(settings, viewModel::update, version, onOpenPage, storage)
}

@OptIn(ExperimentalMaterial3Api::class) // TopAppBar is still experimental in Material 3
@Composable
internal fun SettingsContent(
  settings: AppSettings,
  onChange: (AppSettings) -> Unit,
  version: String,
  onOpenPage: (String) -> Unit,
  storage: @Composable () -> Unit,
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Settings") },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
          ),
      )
    },
    containerColor = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxSize().testTag("screen-settings"),
  ) { padding ->
    ScrollingColumn(
      "settings-scrollbar",
      Modifier.padding(padding).fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(Spacing.lg),
      contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.sm),
    ) {
      UnitsCard(settings, onChange)
      SettingsCard("Appearance") {
        ChoiceRow(
          label = "Theme",
          options =
            listOf(
              ThemeChoice.SYSTEM to "System",
              ThemeChoice.LIGHT to "Light",
              ThemeChoice.DARK to "Dark",
            ),
          selected = settings.theme,
          onSelect = { onChange(settings.copy(theme = it)) },
          tag = "settings-theme",
          optionTag = { "settings-theme-${it.name.lowercase()}" },
        )
      }
      storage()
      AboutCard(version, onOpenPage)
      Spacer(Modifier.padding(bottom = Spacing.lg))
    }
  }
}

@Composable
private fun UnitsCard(settings: AppSettings, onChange: (AppSettings) -> Unit) {
  SettingsCard("Units") {
    ChoiceRow(
      label = "Units",
      options = listOf(LengthUnit.INCH to "Imperial", LengthUnit.MILLIMETRE to "Metric"),
      selected = settings.units,
      onSelect = { onChange(settings.copy(units = it)) },
      tag = "settings-units",
      optionTag = {
        if (it == LengthUnit.INCH) "settings-units-imperial" else "settings-units-metric"
      },
    )
    ChoiceRow(
      label = "Fraction precision",
      supporting = "Imperial only".takeIf { settings.units == LengthUnit.MILLIMETRE },
      options =
        listOf(
          FractionPrecision.SIXTEENTH to "1/16\"",
          FractionPrecision.THIRTY_SECOND to "1/32\"",
        ),
      selected = settings.precision,
      onSelect = { onChange(settings.copy(precision = it)) },
      tag = "settings-precision",
      optionTag = { "settings-precision-${it.denominator}" },
      enabled = settings.units == LengthUnit.INCH,
    )
    Text(
      "Example: ${LocalUnitFormatter.current.format(EXAMPLE_LENGTH)}",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun AboutCard(version: String, onOpenPage: (String) -> Unit) {
  SettingsCard("About") {
    Text("GrainCraft Studio", style = MaterialTheme.typography.titleSmall)
    Text("Version $version", style = MaterialTheme.typography.bodyMedium)
    CompactButton(
      onClick = { onOpenPage(PRIVACY_POLICY) },
      tag = "settings-privacy",
      // Without the usual inset, so it lines up with the text above.
      inset = 0.dp,
    ) {
      Text("Privacy policy")
    }
    Text(
      "Licensed under the Apache License 2.0",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      "Noto Sans font licensed under the SIL Open Font License 1.1",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** A titled card; settings cards share one readable width rather than stretching. */
@Composable
internal fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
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

/** A label on the left and a segmented choice on the right. */
@Composable
private fun <T> ChoiceRow(
  label: String,
  options: List<Pair<T, String>>,
  selected: T,
  onSelect: (T) -> Unit,
  tag: String,
  optionTag: (T) -> String,
  supporting: String? = null,
  enabled: Boolean = true,
) {
  // The choice goes under a label it does not fit beside.
  FlowRow(
    horizontalArrangement = Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column {
      Text(label, style = MaterialTheme.typography.bodyLarge)
      if (supporting != null) {
        Text(
          supporting,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    SingleChoiceSegmentedButtonRow(modifier = Modifier.testTag(tag)) {
      options.forEachIndexed { index, (value, text) ->
        SegmentedButton(
          selected = value == selected,
          onClick = { onSelect(value) },
          shape = SegmentedButtonDefaults.itemShape(index, options.size),
          enabled = enabled,
          label = { Text(text) },
          modifier = Modifier.testTag(optionTag(value)),
        )
      }
    }
  }
}
