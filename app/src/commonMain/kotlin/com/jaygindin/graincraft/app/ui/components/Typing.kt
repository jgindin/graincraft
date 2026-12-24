package com.jaygindin.graincraft.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/** What the user has typed into a field for a number and not yet committed or dropped. */
internal class Typing {
  /** Null when there is none, and the field shows its value. */
  var text by mutableStateOf<String?>(null)
}

private val ENTER_KEYS = setOf(Key.Enter, Key.NumPadEnter)

/**
 * Hands what is typed in this field to [commit] once, when the field loses focus or on Enter,
 * because the start of a number is often a number too: "52" passes through 5. [read] gives the
 * value the text stands for, or null when it cannot be used. Leaving the field drops such text,
 * while Enter keeps it to be finished. Escape drops whatever is typed.
 *
 * With nothing typed, Enter and Escape are left to what is around the field, such as a dialog that
 * Escape closes.
 */
internal fun <T : Any> Modifier.commitsTyping(
  typing: Typing,
  read: (String) -> T?,
  commit: (T) -> Unit,
): Modifier {
  fun finish() {
    val entered = typing.text?.let(read)
    typing.text = null
    if (entered != null) commit(entered)
  }
  return onFocusChanged { if (!it.isFocused) finish() }
    .onPreviewKeyEvent { event ->
      val text = typing.text
      val mine = event.type == KeyEventType.KeyDown && text != null
      when {
        mine && event.key in ENTER_KEYS -> if (read(text) != null) finish()
        mine && event.key == Key.Escape -> typing.text = null
        else -> return@onPreviewKeyEvent false
      }
      true
    }
}
