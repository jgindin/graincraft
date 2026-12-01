package com.jaygindin.graincraft.app.testutil

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.jaygindin.graincraft.app.ui.diagram.LocalDiagramDispatcher
import kotlinx.coroutines.Dispatchers

/** [content] with its diagrams placed at once, so they are drawn when the UI is idle. */
@Composable
fun InstantDiagrams(content: @Composable () -> Unit) {
  CompositionLocalProvider(
    LocalDiagramDispatcher provides Dispatchers.Unconfined,
    content = content,
  )
}
