package com.jaygindin.graincraft.app.ui.components

import androidx.compose.ui.window.DialogProperties

// Without decorFitsSystemWindows = false, the dialog is not told how tall the keyboard is.
internal actual val WideDialogProperties =
  DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
