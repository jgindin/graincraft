package com.gindin.graincraft.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.gindin.graincraft.app.platform.isLinux
import java.awt.event.MouseEvent

// AWT's numbers. X11 numbers the two buttons 8 and 9, and AWT takes off two for the wheel. Its 4
// and 5 there are a wheel or a touchpad moving sideways, which must not go anywhere. Forward is the
// number after back.
private const val LINUX_BACK = 6
private const val WINDOWS_BACK = 4

/** What the app does for AWT's mouse [button] on the system [osName]; null for other buttons. */
internal fun mouseAction(button: Int, osName: String): AppAction? {
  val back = if (isLinux(osName)) LINUX_BACK else WINDOWS_BACK
  return when (button) {
    back -> AppAction.BACK
    back + 1 -> AppAction.FORWARD
    else -> null
  }
}

/**
 * [content] with the mouse's back and forward buttons given to [controller], over any control. An
 * open dialog or menu is not part of [content], so its clicks don't come here.
 */
@Composable
fun MouseNavigation(
  controller: AppController,
  osName: String = System.getProperty("os.name").orEmpty(),
  content: @Composable () -> Unit,
) {
  val buttons =
    Modifier.pointerInput(controller, osName) {
      awaitPointerEventScope {
        while (true) {
          // The initial pass reaches the window before the control under the mouse.
          val event = awaitPointerEvent(PointerEventPass.Initial)
          // AWT's event, because Compose knows five buttons: a press of another has the type
          // Unknown, as its release has.
          val pressed = event.awtEventOrNull?.takeIf { it.id == MouseEvent.MOUSE_PRESSED }
          val action = pressed?.let { mouseAction(it.button, osName) }
          if (action != null) {
            event.changes.forEach { it.consume() }
            // Leaving in the middle of a drag would take away what is being dragged on. A click of
            // button 4 or 5 on Windows still ends a paint stroke, as any other button's does.
            if (!event.buttons.isPrimaryPressed) controller.perform(action)
          }
        }
      }
    }
  Box(Modifier.fillMaxSize().then(buttons)) { content() }
}
