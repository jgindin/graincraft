package com.gindin.graincraft.app.ui.components

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType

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
 *
 * @param onDrop hears that Escape is about to drop what is typed.
 */
internal fun <T : Any> Modifier.commitsTyping(
  typing: Typing,
  read: (String) -> T?,
  commit: (T) -> Unit,
  onDrop: () -> Unit = {},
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
        mine && event.key == Key.Escape -> {
          onDrop()
          typing.text = null
        }
        else -> return@onPreviewKeyEvent false
      }
      true
    }
}

/**
 * For a length: the phone's number pad, because Android's plain number pads have no slash for a
 * fraction like 1-3/4. An on-screen keyboard then also shows its Done key.
 */
internal val LengthKeys =
  KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done)

/** For a number that may have a decimal point, on an on-screen keyboard. */
internal val DecimalKeys =
  KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done)

/** For a whole number, on an on-screen keyboard. */
internal val WholeNumberKeys =
  KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done)

/**
 * Makes an on-screen keyboard's Done key do what Enter does in [commitsTyping], because pressing it
 * is not a key event. A usable number is committed by leaving the field, which also closes the
 * keyboard. Text that cannot be used stays, with the keyboard, to be finished.
 */
@Composable
internal fun <T : Any> commitsOnDone(typing: Typing, read: (String) -> T?): KeyboardActions {
  val focus = LocalFocusManager.current
  return KeyboardActions(
    onDone = {
      val text = typing.text
      if (text == null) defaultKeyboardAction(ImeAction.Done)
      else if (read(text) != null) focus.clearFocus()
    },
  )
}
