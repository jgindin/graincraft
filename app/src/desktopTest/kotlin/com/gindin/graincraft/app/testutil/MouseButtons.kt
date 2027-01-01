package com.gindin.graincraft.app.testutil

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import java.awt.event.MouseEvent
import javax.swing.JPanel

/**
 * Clicks AWT's mouse [button] over the node tagged [at], sending what Compose's window sends for it
 * (`ComposeSceneMediator.onMouseEvent`). The test framework's own mouse has no AWT event.
 *
 * @param dragging the primary button is held meanwhile.
 */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
fun DesktopComposeUiTest.clickAwtButton(button: Int, at: String, dragging: Boolean = false) {
  val position = onNodeWithTag(at).fetchSemanticsNode().boundsInRoot.center
  fun send(type: PointerEventType, awtId: Int, down: Boolean) = runOnUiThread {
    scene.sendPointerEvent(
      eventType = type,
      position = position,
      type = PointerType.Mouse,
      // Compose knows no buttons beyond the fifth.
      buttons =
        PointerButtons(
          isPrimaryPressed = dragging,
          isTertiaryPressed = down && button == 2,
          isSecondaryPressed = down && button == 3,
          isBackPressed = down && button == 4,
          isForwardPressed = down && button == 5,
        ),
      nativeEvent = awtEvent(awtId, if (type == PointerEventType.Move) 0 else button),
      button = if (type == PointerEventType.Move) null else PointerButton(button - 1),
    )
  }
  send(PointerEventType.Move, MouseEvent.MOUSE_MOVED, down = false)
  send(PointerEventType.Press, MouseEvent.MOUSE_PRESSED, down = true)
  send(PointerEventType.Release, MouseEvent.MOUSE_RELEASED, down = false)
  waitForIdle()
}

/** AWT makes no event for a button this computer's mouse lacks, so the number is overridden. */
private fun awtEvent(id: Int, button: Int): MouseEvent =
  object : MouseEvent(JPanel(), id, 0L, 0, 0, 0, 1, false) {
    override fun getButton(): Int = button
  }
