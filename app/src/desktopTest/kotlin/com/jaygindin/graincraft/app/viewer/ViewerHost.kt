package com.jaygindin.graincraft.app.viewer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_HEIGHT
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_VERSION
import com.jaygindin.graincraft.app.testutil.SCREENSHOT_WIDTH
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import javax.swing.SwingUtilities

internal val PHONE = IntSize(PHONE_WIDTH, PHONE_HEIGHT)
internal val TABLET = IntSize(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT)

/** Two boards, the newest first in the list: `walnut` and `oak`. */
internal fun platformWithBoards() =
  FakePlatform().apply {
    store.designs["walnut"] =
      PreviewExamples.a.copy(id = "walnut", name = "Walnut and maple", updatedAtMillis = 2)
    store.designs["oak"] = oak.copy(id = "oak", name = "Oak stripes", updatedAtMillis = 1)
  }

/** The device around the viewer: its window, its back button and whether the app is on screen. */
internal class FakeDevice(size: IntSize) : LifecycleOwner, NavigationEventDispatcherOwner {
  var size by mutableStateOf(size)

  override val lifecycle =
    LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }

  override val navigationEventDispatcher = NavigationEventDispatcher()
  private val backButton = DirectNavigationEventInput().also(navigationEventDispatcher::addInput)

  fun pressBack() = backButton.backCompleted()

  /** Lifecycles only change on the main thread. */
  fun leaveApp() = SwingUtilities.invokeAndWait { lifecycle.currentState = Lifecycle.State.CREATED }
}

private class FixedWindow(override val containerSize: IntSize) : WindowInfo {
  override val isWindowFocused = true
}

/**
 * Shows the whole viewer on a device of [size], in dp and pixels alike.
 *
 * @param turns gives the window room for the device both ways up, so a test can turn it. Dialogs
 *   take the whole window, so a test about their width passes false.
 */
@OptIn(ExperimentalTestApi::class)
internal fun viewer(
  size: IntSize,
  platform: FakePlatform = platformWithBoards(),
  printer: FakePrinter = FakePrinter(),
  turns: Boolean = true,
  check: ComposeUiTest.(FakeDevice) -> Unit,
) {
  val longest = maxOf(size.width, size.height)
  val window = if (turns) IntSize(longest, longest) else size
  runDesktopComposeUiTest(window.width, window.height) {
    val device = FakeDevice(size)
    setContent {
      CompositionLocalProvider(
        LocalWindowInfo provides FixedWindow(device.size),
        LocalLifecycleOwner provides device,
        LocalNavigationEventDispatcherOwner provides device,
      ) {
        Box(
          Modifier.requiredSize(device.size.width.dp, device.size.height.dp)
            .testTag("viewer-device"),
        ) {
          ViewerShell(platform.graph, printer, SCREENSHOT_VERSION)
        }
      }
    }
    waitForIdle()
    check(device)
  }
}

/** Clicks the control tagged [tag], and returns it once the screen has settled. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.tap(tag: String): SemanticsNodeInteraction =
  onNodeWithTag(tag).performClick().also { waitForIdle() }

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.bounds(tag: String): Rect =
  onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
