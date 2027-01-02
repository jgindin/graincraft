package com.gindin.graincraft.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.clickAwtButton
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.openInApp
import com.gindin.graincraft.app.viewer.oak
import com.gindin.graincraft.app.viewer.tap

private val onLinux = System.getProperty("os.name").startsWith("Linux")

/** AWT's numbers of the mouse's back and forward buttons. */
internal val BACK = if (onLinux) 6 else 4
internal val FORWARD = BACK + 1

/** The running app with the designs "a", which is open, and "oak". */
@OptIn(ExperimentalTestApi::class)
internal fun inApp(
  platform: FakePlatform = FakePlatform(),
  controller: AppController = AppController(),
  check: DesktopComposeUiTest.(FakePlatform) -> Unit,
) =
  runDesktopComposeUiTest(1400, 900) {
    platform.store.designs["oak"] = oak.copy(id = "oak", name = "Oak stripes")
    openInApp(platform, controller)
    check(platform)
  }

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.open(id: String) {
  awaitTag("design-card-$id")
  tap("design-card-$id")
  awaitTag("dim-width")
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitEditorOf(name: String) {
  awaitTag("dim-width")
  onNodeWithTag("editor-name").assertTextContains(name)
}

/** Clicks [button] over a control, which must not stop it. */
@OptIn(ExperimentalTestApi::class)
internal fun DesktopComposeUiTest.mouse(button: Int, at: String = "rail-settings") =
  clickAwtButton(button, at)
