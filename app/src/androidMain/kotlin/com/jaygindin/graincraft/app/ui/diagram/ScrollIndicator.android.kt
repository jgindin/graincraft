package com.jaygindin.graincraft.app.ui.diagram

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Nothing: a wide diagram is swiped sideways, and Compose has no scrollbar on Android. */
@Composable
internal actual fun HorizontalScrollIndicator(state: ScrollState, modifier: Modifier) = Unit
