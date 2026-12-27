package com.jaygindin.graincraft.app.ui.settings

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What the app runs on, as its texts call it.
 *
 * @property word its name in the middle of a sentence.
 * @property signingIn what to say while Google's own page has the owner's attention.
 */
internal enum class HostDevice(val word: String, val signingIn: String) {
  COMPUTER("computer", "Finish signing in in your browser"),
  MOBILE("device", "Finish signing in"),
}

internal val LocalHostDevice = staticCompositionLocalOf { HostDevice.COMPUTER }
