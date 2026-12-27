package com.jaygindin.graincraft.app.ui.components

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

private const val HALF = 0.5f

@Composable
internal actual fun SystemBarIcons() {
  val view = LocalView.current
  // A dialog has a window of its own.
  val window = (view.parent as? DialogWindowProvider)?.window ?: LocalActivity.current?.window
  val onLight = MaterialTheme.colorScheme.background.luminance() > HALF
  SideEffect {
    if (window != null) {
      val bars = WindowCompat.getInsetsController(window, view)
      bars.isAppearanceLightStatusBars = onLight
      bars.isAppearanceLightNavigationBars = onLight
    }
  }
}
