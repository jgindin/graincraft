package com.jaygindin.graincraft.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties

/** For a dialog that is wider than the platform makes them; goes with [wideDialog]. */
internal expect val WideDialogProperties: DialogProperties

/** As wide as [max] allows, and clear of an on-screen keyboard, so its buttons stay in reach. */
internal fun Modifier.wideDialog(max: Dp): Modifier =
  safeDrawingPadding().widthIn(max = max).fillMaxWidth()
