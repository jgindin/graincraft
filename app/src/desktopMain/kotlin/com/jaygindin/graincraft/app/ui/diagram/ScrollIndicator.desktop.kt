package com.jaygindin.graincraft.app.ui.diagram

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The desktop's own scrollbar, so a mouse can drag a wide diagram sideways, in the theme's outline
 * colour (ink when hovered) so it shows on a light or a dark surface.
 */
@Composable
internal actual fun HorizontalScrollIndicator(state: ScrollState, modifier: Modifier) {
  val base = LocalScrollbarStyle.current
  val colours = MaterialTheme.colorScheme
  val style =
    ScrollbarStyle(
      minimalHeight = base.minimalHeight,
      thickness = base.thickness,
      shape = base.shape,
      hoverDurationMillis = base.hoverDurationMillis,
      unhoverColor = colours.outline,
      hoverColor = colours.onSurface,
    )
  HorizontalScrollbar(rememberScrollbarAdapter(state), modifier.fillMaxWidth(), style = style)
}
