package com.jaygindin.graincraft.app.ui.components

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The desktop's scrollbar style in the theme's outline colour (ink when hovered), so a bar shows on
 * a light or a dark surface.
 */
@Composable
internal fun themedScrollbarStyle(): ScrollbarStyle {
  val base = LocalScrollbarStyle.current
  val colours = MaterialTheme.colorScheme
  return ScrollbarStyle(
    minimalHeight = base.minimalHeight,
    thickness = base.thickness,
    shape = base.shape,
    hoverDurationMillis = base.hoverDurationMillis,
    unhoverColor = colours.outline,
    hoverColor = colours.onSurface,
  )
}

@Composable
internal actual fun VerticalScrollIndicator(state: ScrollState, modifier: Modifier) {
  VerticalScrollbar(rememberScrollbarAdapter(state), modifier, style = themedScrollbarStyle())
}

@Composable
internal actual fun VerticalScrollIndicator(state: LazyListState, modifier: Modifier) {
  VerticalScrollbar(rememberScrollbarAdapter(state), modifier, style = themedScrollbarStyle())
}

@Composable
internal actual fun VerticalScrollIndicator(state: LazyGridState, modifier: Modifier) {
  VerticalScrollbar(rememberScrollbarAdapter(state), modifier, style = themedScrollbarStyle())
}
