package com.jaygindin.graincraft.app.ui.components

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
 * @param blankWhenZero shows a zero as an empty field with "0" as its placeholder, so a new entry
 *   is typed without clearing it first; an empty field is then zero.
 * @param live also hands over each usable length as it is typed, and the one from before the typing
 *   while there is none. For a form whose button uses the length: a tap on it leaves the focus in
 *   this field.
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
  blankWhenZero: Boolean = false,
  live: Boolean = false,
) {
  val formatter = LocalUnitFormatter.current
  val typing = remember { Typing() }
  fun read(text: String) = readLength(text, formatter.unit, allowZero, blankWhenZero, check)
  fun usable(text: String) = (read(text) as? LengthParse.Ok)?.length
  val handOver = liveHandOver(live, value, typing, ::usable, onValueChange)
  val error = (typing.text?.let(::read) as? LengthParse.Error)?.reason
  val problem = error ?: if (typing.text == null) check(value) else null
  OutlinedTextField(
    value =
      typing.text ?: if (blankWhenZero && value == Length.ZERO) "" else formatter.format(value),
    onValueChange = {
      handOver(it)
      typing.text = it
    },
    label = { Text(label) },
    placeholder = if (blankWhenZero) ({ Text(formatter.format(Length.ZERO)) }) else null,
    enabled = enabled,
    singleLine = true,
    keyboardOptions = DoneKey,
    keyboardActions = commitsOnDone(typing, ::usable),
    isError = problem != null,
    supportingText = (problem ?: supportingText)?.let { { Text(it) } },
    modifier =
      modifier
        .testTag(testTag)
        .commitsTyping(
          typing,
          read = ::usable,
          commit = { if (it != value) onValueChange(it) },
          onDrop = { handOver(null) },
        ),
  )
}

/**
 * What a [live] field calls before each change to what is typed, null when it is dropped: hands
 * over the usable length, or the one from before the typing.
 */
@Composable
private fun liveHandOver(
  live: Boolean,
  value: Length,
  typing: Typing,
  usable: (String) -> Length?,
  onValueChange: (Length) -> Unit,
): (String?) -> Unit {
  var before by remember { mutableStateOf(value) }
  return { text ->
    if (typing.text == null) before = value
    if (live) onValueChange(text?.let(usable) ?: before)
  }
}

/** The length [text] stands for, or why the field cannot use it. */
private fun readLength(
  text: String,
  unit: LengthUnit,
  allowZero: Boolean,
  blankWhenZero: Boolean,
  check: (Length) -> String?,
): LengthParse {
  val parsed =
    if (blankWhenZero && text.isBlank()) LengthParse.Ok(Length.ZERO) else parseLength(text, unit)
  if (parsed !is LengthParse.Ok) return parsed
  val reason =
    if (!allowZero && parsed.length <= Length.ZERO) "Must be more than zero"
    else check(parsed.length)
  return reason?.let { LengthParse.Error(it) } ?: parsed
}
