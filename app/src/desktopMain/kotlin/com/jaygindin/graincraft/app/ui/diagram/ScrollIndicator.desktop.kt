package com.jaygindin.graincraft.app.ui.diagram

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.jaygindin.graincraft.app.ui.components.themedScrollbarStyle

/** The desktop's own scrollbar, so a mouse can drag a wide diagram sideways. */
@Composable
internal actual fun HorizontalScrollIndicator(state: ScrollState, modifier: Modifier) {
  HorizontalScrollbar(
    rememberScrollbarAdapter(state),
    modifier.fillMaxWidth(),
    style = themedScrollbarStyle(),
  )
}
