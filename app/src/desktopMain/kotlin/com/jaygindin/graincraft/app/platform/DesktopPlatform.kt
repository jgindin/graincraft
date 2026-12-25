package com.jaygindin.graincraft.app.platform

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.dialogs.openFileSaver
import java.awt.Desktop
import java.io.File
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The desktop portal's file dialogs, through FileKit. */
class DesktopFileDialogs : FileDialogs {
  override suspend fun openDesignFile(): String? {
    // A design file ends in .graincraft.json, whose last extension is json.
    val picked = FileKit.openFilePicker(type = FileKitType.File("json")) ?: return null
    return withContext(Dispatchers.IO) { picked.file.readText() }
  }

  override suspend fun saveFile(
    suggestedName: String,
    extension: String,
    contents: String,
  ): SaveResult {
    val picked =
      FileKit.openFileSaver(suggestedName, defaultExtension = extension)
        ?: return SaveResult.Cancelled
    return withContext(Dispatchers.IO) { writeFile(picked.file, contents) }
  }
}

/** Writes [contents] to [file], reporting a failure (a full disk, no permission) as a result. */
internal fun writeFile(file: File, contents: String): SaveResult =
  try {
    file.writeText(contents)
    SaveResult.Saved(file.absolutePath)
  } catch (e: IOException) {
    SaveResult.Failed(e.message ?: e.javaClass.simpleName)
  }

/**
 * The command that opens [path] with the system handler, or null where AWT's `Desktop.open` is the
 * way: Windows and macOS have no `xdg-open`, and AWT reaches their own shell handlers.
 */
internal fun openCommand(osName: String, path: String): List<String>? =
  if (isWindows(osName) || osName.startsWith("Mac", ignoreCase = true)) null
  else listOf("xdg-open", path)

/**
 * Opens files and folders with `xdg-open` on Linux, which honours the user's default applications
 * better than AWT does there, and with AWT's `Desktop.open` on Windows and macOS, where it calls
 * the system handler. AWT also serves where `xdg-open` is missing.
 */
class DesktopExternalBrowser(private val osName: String = System.getProperty("os.name").orEmpty()) :
  ExternalBrowser {
  override fun openFile(path: String) = open(path) { it.open(File(path)) }

  override fun openPage(url: String) = open(url) { it.browse(URI(url)) }

  override fun openFolder(path: String) {
    // The folder may not exist until the first save; create it so the file manager can show it.
    File(path).mkdirs()
    openFile(path)
  }

  private fun open(target: String, withAwt: (Desktop) -> Unit) {
    val command = openCommand(osName, target)
    if (command == null) {
      openWithAwt(withAwt)
      return
    }
    try {
      ProcessBuilder(command).start()
    } catch (_: IOException) {
      openWithAwt(withAwt)
    }
  }

  private fun openWithAwt(action: (Desktop) -> Unit) {
    // AWT blocks until the handler starts, so it runs off the UI thread.
    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
      Thread {
        try {
          action(Desktop.getDesktop())
        } catch (_: IOException) {
          // No app on this desktop opens it; the user still has what the app showed them.
        }
      }
        .apply { isDaemon = true }
        .start()
    }
  }
}
