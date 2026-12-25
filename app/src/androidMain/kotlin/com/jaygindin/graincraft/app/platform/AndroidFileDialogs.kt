package com.jaygindin.graincraft.app.platform

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.readString
import io.github.vinceglb.filekit.size
import io.github.vinceglb.filekit.writeString
import java.io.IOException

// Far more than any design, and little enough to read into memory.
private const val MAX_DESIGN_BYTES = 10_000_000L

/** Android's own file picker, through FileKit, which the activity gives itself to. */
internal class AndroidFileDialogs : FileDialogs {
  override suspend fun openDesignFile(): String? {
    // Every file can be chosen: apps that hand files over, such as mail, often do not know that a
    // design is JSON, and Android would then grey it out.
    val picked = FileKit.openFilePicker(type = FileKitType.File()) ?: return null
    if (picked.size() > MAX_DESIGN_BYTES) throw IOException("it is too large to be a design")
    return picked.readString()
  }

  override suspend fun saveFile(
    suggestedName: String,
    extension: String,
    contents: String,
  ): SaveResult {
    val picked: PlatformFile =
      FileKit.openFileSaver(suggestedName, defaultExtension = extension)
        ?: return SaveResult.Cancelled
    return try {
      picked.writeString(contents)
      SaveResult.Saved(suggestedName)
    } catch (e: IOException) {
      SaveResult.Failed(e.message ?: e.javaClass.simpleName)
    }
  }
}
