package com.gindin.graincraft

import android.text.InputType
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val WAIT = 20_000L
private val INPUT_TYPE = Regex("""inputType=0x([0-9a-f]+)""")

/** Which on-screen keyboard Android opens, which only a device can show. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class KeyboardOnAndroidTest {
  @get:Rule val app = createAndroidComposeRule<MainActivity>()

  private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

  private fun inputMethod() = device.executeShellCommand("dumpsys input_method")

  /** Whether the field being typed in now asks for this kind of keyboard. */
  private fun shownFor(typeClass: Int): Boolean {
    val served = inputMethod().substringAfter("mInputEditorInfo:", "")
    val type = INPUT_TYPE.find(served)?.groupValues?.get(1)?.toInt(radix = 16) ?: return false
    return type and InputType.TYPE_MASK_CLASS == typeClass
  }

  private fun awaitKeyboard() = app.waitUntil(WAIT) { "mInputShown=true" in inputMethod() }

  @Before
  fun addLumber() {
    app.onNodeWithTag("nav-lumber").performClick()
    app.waitUntilAtLeastOneExists(hasTestTag("rack-add"), WAIT)
    app.onNodeWithTag("rack-add").performClick()
    app.waitUntilAtLeastOneExists(hasTestTag("piece-wood"), WAIT)
  }

  @Test
  fun theWoodSearchOpensTheKeyboard() {
    app.onNodeWithTag("piece-wood").performClick()
    app.onNodeWithTag("piece-wood-search").performClick()
    awaitKeyboard()
  }

  @Test
  fun aLengthOpensTheNumberPad() {
    app.onNodeWithTag("piece-width").performClick()
    awaitKeyboard()
    app.waitUntil(WAIT) { shownFor(InputType.TYPE_CLASS_PHONE) }
  }
}
