package com.jaygindin.graincraft.app.ui.components

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthParse
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.parseLength

/**
 * A text field for a length. While the user is typing it keeps exactly what they typed and shows
 * why it is not a usable length yet; otherwise it shows [value] in the chosen units.
 *
 * A usable length goes to [onValueChange] once, when the field loses focus or on Enter, because the
 * start of a length is often a length too: "1/16" passes through 1". Leaving the field with
 * anything else in it, or pressing Escape, goes back to [value].
 *
 * @param supportingText help shown under the field when the text is valid.
 * @param allowZero false when the build math needs a length above zero.
 * @param check why a length can't be used, or null. A typed length with a reason is not committed,
 *   and a [value] with one shows it, so a saved value that can't be built says why here too.
 */
@Composable
fun LengthField(
  label: String,
  value: Length,
  onValueChange: (Length) -> Unit,
  modifier: Modifier = Modifier,
  testTag: String,
  supportingText: String? = null,
  allowZero: Boolean = true,
  enabled: Boolean = true,
  check: (Length) -> String? = { null },
) {
  val formatter = LocalUnitFormatter.current
  val typing = remember { LengthTyping() }
  val read = typing.read(formatter.unit, allowZero, check)
  val error = (read as? LengthParse.Error)?.reason
  val problem = error ?: if (typing.text == null) check(value) else null
  // Reads the text again, as the last key press may not have been composed yet.
  fun finish() {
    val entered = typing.read(formatter.unit, allowZero, check)
    typing.text = null
    if (entered is LengthParse.Ok && entered.length != value) onValueChange(entered.length)
  }
  OutlinedTextField(
    value = typing.text ?: formatter.format(value),
    onValueChange = { typing.text = it },
    label = { Text(label) },
    enabled = enabled,
    singleLine = true,
    isError = problem != null,
    supportingText = (problem ?: supportingText)?.let { { Text(it) } },
    modifier =
      modifier
        .testTag(testTag)
        .onFocusChanged { if (!it.isFocused) finish() }
        .onPreviewKeyEvent { event ->
          typing.onKey(
            event,
            // Text that is not a length yet stays, with its error, to be finished.
            onEnter = {
              if (typing.read(formatter.unit, allowZero, check) is LengthParse.Ok) finish()
            },
          )
        },
  )
}

private val ENTER_KEYS = setOf(Key.Enter, Key.NumPadEnter)

/** What the user has typed into a [LengthField] and not yet committed or dropped. */
private class LengthTyping {
  /** Null when there is none, and the field shows its value. */
  var text by mutableStateOf<String?>(null)

  /** The length typed, or why it cannot be used; null when nothing is typed. */
  fun read(unit: LengthUnit, allowZero: Boolean, check: (Length) -> String?): LengthParse? {
    val parsed = text?.let { parseLength(it, unit) }
    if (parsed !is LengthParse.Ok) return parsed
    val reason =
      if (!allowZero && parsed.length <= Length.ZERO) "Must be more than zero"
      else check(parsed.length)
    return reason?.let { LengthParse.Error(it) } ?: parsed
  }

  /**
   * Takes Enter and Escape while something is typed. With nothing typed they are left to what is
   * around the field, such as a dialog that Escape closes.
   */
  fun onKey(event: KeyEvent, onEnter: () -> Unit): Boolean {
    val mine = event.type == KeyEventType.KeyDown && text != null
    when {
      mine && event.key in ENTER_KEYS -> onEnter()
      mine && event.key == Key.Escape -> text = null
      else -> return false
    }
    return true
  }
}
