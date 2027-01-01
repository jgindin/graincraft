package com.gindin.graincraft.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

private val NUMBER_KEYS =
  listOf(
    listOf(Key.One, Key.NumPad1),
    listOf(Key.Two, Key.NumPad2),
    listOf(Key.Three, Key.NumPad3),
    listOf(Key.Four, Key.NumPad4),
    listOf(Key.Five, Key.NumPad5),
    listOf(Key.Six, Key.NumPad6),
    listOf(Key.Seven, Key.NumPad7),
    listOf(Key.Eight, Key.NumPad8),
  )

/**
 * The app action for [key] pressed with these modifiers, or null for a key the app leaves to
 * whatever has focus. Every shortcut needs Ctrl, and Shift only goes with Z, for redo, except Alt
 * with the left and right arrows, which no text field uses on Linux or Windows, and the painting
 * keys: B, F and I and 1 to 8 alone, which only the focused paint canvas takes.
 */
internal fun shortcutAction(
  key: Key,
  ctrl: Boolean,
  shift: Boolean = false,
  alt: Boolean = false,
  meta: Boolean = false,
): AppAction? {
  return when {
    meta -> null
    alt -> if (ctrl || shift) null else altAction(key)
    !ctrl -> if (shift) null else paintAction(key)
    shift -> if (key == Key.Z) AppAction.REDO else null
    else -> ctrlAction(key)
  }
}

private fun altAction(key: Key): AppAction? =
  when (key) {
    Key.DirectionLeft -> AppAction.BACK
    Key.DirectionRight -> AppAction.FORWARD
    else -> null
  }

private fun ctrlAction(key: Key): AppAction? =
  when (key) {
    Key.N -> AppAction.NEW_DESIGN
    Key.Z -> AppAction.UNDO
    Key.Y -> AppAction.REDO
    Key.P -> AppAction.EXPORT_PACKET
    Key.F -> AppAction.FIND_WOOD
    else -> null
  }

/**
 * Handles a key press seen by the window before any field: true when it was one of the app's
 * shortcuts and a screen on show did it.
 */
fun AppController.onKeyEvent(event: KeyEvent): Boolean {
  val action =
    if (event.type == KeyEventType.KeyDown) {
      shortcutAction(
        event.key,
        ctrl = event.isCtrlPressed,
        shift = event.isShiftPressed,
        alt = event.isAltPressed,
        meta = event.isMetaPressed,
      )
    } else {
      null
    }
  return action != null && perform(action)
}

private fun paintAction(key: Key): AppAction? =
  when (key) {
    Key.B -> AppAction.BRUSH
    Key.F -> AppAction.FILL
    Key.I -> AppAction.PICK
    else -> AppAction.SPECIES.getOrNull(NUMBER_KEYS.indexOfFirst { key in it })
  }
