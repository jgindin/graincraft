package com.gindin.graincraft.app

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.gindin.graincraft.app.data.FileWorkspaceStore
import com.gindin.graincraft.app.data.WindowPlacement
import com.gindin.graincraft.app.data.appDataRoot
import com.gindin.graincraft.app.platform.Clock
import com.gindin.graincraft.app.platform.DesktopExternalBrowser
import com.gindin.graincraft.app.platform.DesktopFileDialogs
import com.gindin.graincraft.app.platform.ExternalBrowser
import com.gindin.graincraft.app.platform.SkiaArgbImageFactory
import com.gindin.graincraft.app.platform.computerName
import com.gindin.graincraft.app.sync.Storage
import com.gindin.graincraft.app.sync.auth.desktopTokenStore
import com.gindin.graincraft.app.sync.desktopStorageHost
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.graincraft_studio
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.Path
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.painterResource

private const val DEFAULT_WIDTH = 1280
private const val DEFAULT_HEIGHT = 800
private const val MIN_WIDTH = 1024
private const val MIN_HEIGHT = 700

fun main() {
  val clock = System::currentTimeMillis
  val root =
    appDataRoot(System.getProperty("os.name"), System.getenv(), System.getProperty("user.home"))
  val store = FileWorkspaceStore(root, clock)
  val browser = DesktopExternalBrowser()
  val newId = { UUID.randomUUID().toString() }
  val storage = desktopStorage(store, root, browser, clock, newId)
  storage.start()
  val graph =
    AppGraph(
      store = store,
      dialogs = DesktopFileDialogs(),
      browser = browser,
      clock = clock,
      newId = newId,
      images = SkiaArgbImageFactory,
      storage = storage,
    )
  val saved = runBlocking { store.loadSettings().window }
  val placement = restorablePlacement(saved, screenBounds())

  application {
    val state =
      rememberWindowState(
        position =
          placement?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition.PlatformDefault,
        size =
          placement?.let { DpSize(it.width.dp, it.height.dp) }
            ?: DpSize(DEFAULT_WIDTH.dp, DEFAULT_HEIGHT.dp),
      )
    val controller = remember { AppController() }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    Window(
      onCloseRequest = {
        // A second click on the close button while the first is still writing changes nothing.
        if (!closing) {
          closing = true
          scope.launch {
            // Whatever fails, the window must close: later clicks on the button do nothing.
            try {
              controller.prepareToClose(placementOf(state))
              storage.syncing.finish()
            } finally {
              exitApplication()
            }
          }
        }
      },
      state = state,
      title = "GrainCraft Studio",
      icon = painterResource(Res.drawable.graincraft_studio),
      onPreviewKeyEvent = { controller.onKeyEvent(it) },
    ) {
      LaunchedEffect(Unit) { window.minimumSize = Dimension(MIN_WIDTH, MIN_HEIGHT) }
      MouseNavigation(controller) { App(graph, controller) }
    }
  }
}

/** Syncing runs beside the window, and one failure in it stops nothing else. */
private fun desktopStorage(
  store: FileWorkspaceStore,
  root: Path,
  browser: ExternalBrowser,
  clock: Clock,
  newId: () -> String,
): Storage {
  val tokens = desktopTokenStore(System.getProperty("os.name"), root.resolve("sync"))
  val name = computerName(System.getenv(), Path("/etc/hostname"))
  val host = desktopStorageHost(store, name, tokens, browser, clock)
  return Storage(host, clock, newId, CoroutineScope(SupervisorJob() + Dispatchers.Default))
}

/**
 * [saved] if any part of it is on one of [screens]; a placement left over from a monitor that is
 * gone would open the window where nobody can see it.
 */
internal fun restorablePlacement(
  saved: WindowPlacement?,
  screens: List<Rectangle>,
): WindowPlacement? {
  if (saved == null) return null
  val bounds = Rectangle(saved.x, saved.y, saved.width, saved.height)
  return saved.takeIf { screens.any { it.intersects(bounds) } }
}

private fun screenBounds(): List<Rectangle> =
  GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map {
    it.defaultConfiguration.bounds
  }

/** The window's position and size, or null while the platform still places it. */
private fun placementOf(state: WindowState): WindowPlacement? {
  val position = state.position as? WindowPosition.Absolute ?: return null
  return WindowPlacement(
    x = position.x.value.roundToInt(),
    y = position.y.value.roundToInt(),
    width = state.size.width.value.roundToInt(),
    height = state.size.height.value.roundToInt(),
  )
}
