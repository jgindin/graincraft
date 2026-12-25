package com.jaygindin.graincraft.app.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// Nothing: screens are swiped, and Compose has no scrollbar on Android.

@Composable
internal actual fun VerticalScrollIndicator(state: ScrollState, modifier: Modifier) = Unit

@Composable
internal actual fun VerticalScrollIndicator(state: LazyListState, modifier: Modifier) = Unit

@Composable
internal actual fun VerticalScrollIndicator(state: LazyGridState, modifier: Modifier) = Unit
