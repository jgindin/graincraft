package com.jaygindin.graincraft.app.ui.components

import androidx.compose.runtime.Composable

/**
 * Keeps the system's clock and icons readable over the window this is called in, whose theme may
 * not be the system's. Does nothing where the system draws none over the app.
 */
@Composable internal expect fun SystemBarIcons()
