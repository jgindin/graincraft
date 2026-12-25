package com.jaygindin.graincraft.app.ui.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.theme.Spacing

private val COMPACT_BUTTON_HEIGHT = 32.dp

/** A text button without the room Material keeps around it for a finger, to sit among text. */
@Composable
internal fun CompactButton(
  onClick: () -> Unit,
  tag: String,
  enabled: Boolean = true,
  inset: Dp = Spacing.md,
  content: @Composable RowScope.() -> Unit,
) {
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    TextButton(
      onClick,
      enabled = enabled,
      contentPadding = PaddingValues(horizontal = inset, vertical = Spacing.xs),
      modifier = Modifier.heightIn(min = COMPACT_BUTTON_HEIGHT).testTag(tag),
      content = content,
    )
  }
}
