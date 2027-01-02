package com.gindin.graincraft.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.testutil.clickAwtButton
import kotlin.test.Test
import kotlin.test.assertEquals

private const val LINUX = "Linux"
private const val WINDOWS = "Windows 11"
private const val CONTROL = "the control was pressed"

@OptIn(ExperimentalTestApi::class)
class MouseNavigationTest {
  /** What the app is asked to do, or [CONTROL], for a click of each of [buttons] on a control. */
  private fun clicked(osName: String, vararg buttons: Int): List<Any> {
    val asked = mutableListOf<Any>()
    runDesktopComposeUiTest(400, 300) {
      val controller = AppController()
      controller.register(
        listOf(AppAction.BACK, AppAction.FORWARD).associateWith { { asked += it } },
      )
      setContent {
        MouseNavigation(controller, osName) {
          Box(Modifier.size(100.dp).testTag("control").pressed { asked += CONTROL })
        }
      }
      for (button in buttons) clickAwtButton(button, at = "control")
    }
    return asked
  }

  @Test
  fun onWindowsTheFourthAndFifthButtonsGoBackAndForwardOnceEach() {
    assertEquals(listOf<Any>(AppAction.BACK, AppAction.FORWARD), clicked(WINDOWS, 4, 5))
  }

  @Test
  fun onLinuxTheSixthAndSeventhDo() {
    assertEquals(listOf<Any>(AppAction.BACK, AppAction.FORWARD), clicked(LINUX, 6, 7))
  }

  /** A wheel, or two fingers on a touchpad, moving sideways. */
  @Test
  fun onLinuxTheFourthAndFifthGoNowhere() {
    assertEquals(listOf<Any>(CONTROL, CONTROL), clicked(LINUX, 4, 5))
  }

  @Test
  fun theOtherButtonsAreLeftToTheControl() {
    for (os in listOf(LINUX, WINDOWS)) {
      assertEquals(listOf<Any>(CONTROL, CONTROL), clicked(os, 2, 3))
    }
  }
}

/** Calls [onPress] for a press of any button that nothing took first. */
private fun Modifier.pressed(onPress: () -> Unit) =
  pointerInput(Unit) {
    awaitPointerEventScope {
      while (true) {
        val event = awaitPointerEvent()
        val taken = event.changes.any { it.isConsumed }
        if (event.type == PointerEventType.Press && !taken) onPress()
      }
    }
  }
