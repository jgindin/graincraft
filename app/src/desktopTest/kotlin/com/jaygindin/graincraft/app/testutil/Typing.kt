package com.jaygindin.graincraft.app.testutil

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus

/** Clears the field and types [text] one character at a time, as a person does, and stops there. */
fun SemanticsNodeInteraction.typeText(text: String) {
  requestFocus()
  performTextClearance()
  text.forEach { performTextInput(it.toString()) }
}

/** Puts [text] in the field and presses Enter, which is when a length field commits. */
fun SemanticsNodeInteraction.enterText(text: String) {
  requestFocus()
  performTextReplacement(text)
  press(Key.Enter)
}

@OptIn(ExperimentalTestApi::class)
fun SemanticsNodeInteraction.press(key: Key) {
  performKeyInput { pressKey(key) }
}
