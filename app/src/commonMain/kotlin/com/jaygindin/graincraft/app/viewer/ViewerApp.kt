package com.jaygindin.graincraft.app.viewer

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import com.jaygindin.graincraft.app.Destination
import com.jaygindin.graincraft.app.PlaceholderScreen
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme

/** The app that shows boards without editing them, which is what Android runs. */
@Composable
fun ViewerApp() {
  GrainCraftTheme(dark = isSystemInDarkTheme()) {
    Surface(color = MaterialTheme.colorScheme.background) { PlaceholderScreen(Destination.DESIGNS) }
  }
}
