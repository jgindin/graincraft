package com.gindin.graincraft.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import com.gindin.graincraft.app.ui.theme.Spacing

/** A switch and what it turns on, as one control: clicking the words turns it too. */
@Composable
internal fun LabelledSwitch(
  label: String,
  tag: String,
  checked: Boolean,
  onChange: (Boolean) -> Unit,
  gap: Dp = Spacing.sm,
  style: TextStyle = LocalTextStyle.current,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(gap),
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.switchedBy(checked, tag, onChange = onChange),
  ) {
    SwitchOfRow(checked)
    Text(label, style = style)
  }
}

/** The same across a pane, with its switch at the end of the row. */
@Composable
internal fun SwitchRow(
  label: String,
  tag: String,
  checked: Boolean,
  enabled: Boolean = true,
  onChange: (Boolean) -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth().switchedBy(checked, tag, enabled, onChange),
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    SwitchOfRow(checked, enabled)
  }
}

private fun Modifier.switchedBy(
  checked: Boolean,
  tag: String,
  enabled: Boolean = true,
  onChange: (Boolean) -> Unit,
): Modifier =
  toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange).testTag(tag)

/** The row takes the clicks. A switch that takes none has to be given its usual room. */
@Composable
private fun SwitchOfRow(checked: Boolean, enabled: Boolean = true) {
  Switch(
    checked = checked,
    onCheckedChange = null,
    enabled = enabled,
    modifier = Modifier.minimumInteractiveComponentSize(),
  )
}
