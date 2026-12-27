package com.jaygindin.graincraft.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.theme.Spacing

// Where Material's compact window ends. The desktop's window is never this narrow.
private val COMPACT_WIDTH = 600.dp
// Where its expanded window starts, which has room for two panes.
private val EXPANDED_WIDTH = 840.dp
private val SEARCH_WIDTH = 320.dp

/** True in a window as narrow as an upright phone's, where a screen stacks what it sets in rows. */
@Composable internal fun isNarrow(): Boolean = windowWidth() < COMPACT_WIDTH

/** True in a window with room for a list and its details side by side. */
@Composable internal fun isExpanded(): Boolean = windowWidth() >= EXPANDED_WIDTH

@Composable
private fun windowWidth(): Dp {
  val width = LocalWindowInfo.current.containerSize.width
  return with(LocalDensity.current) { width.toDp() }
}

/** The space at each side of a screen. */
@Composable internal fun screenMargin(): Dp = if (isNarrow()) Spacing.lg else Spacing.xl

/** A search field has a line of its own where it would leave no room for the filters beside it. */
@Composable
internal fun searchWidth(): Modifier =
  if (isNarrow()) Modifier.fillMaxWidth() else Modifier.width(SEARCH_WIDTH)
