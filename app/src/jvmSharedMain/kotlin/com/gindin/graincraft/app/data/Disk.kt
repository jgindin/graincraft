package com.gindin.graincraft.app.data

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.attribute.FileTime
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex

/**
 * The text of [file]. `Files.readString` does the same but only from Android 13.
 *
 * @throws IOException if it cannot be read or is not UTF-8.
 */
internal fun readText(file: Path): String =
  Files.readAllBytes(file).decodeToString(throwOnInvalidSequence = true)

/** The data folder as the store and the sync engine share it. Callers of the rest hold [lock]. */
internal class Disk(val root: Path) {
  /**
   * Serialises every write, so two saves never share a temp file or land inside a sync's check, and
   * every read, so no file is replaced while it is open, which Windows refuses.
   */
  val lock = Mutex()

  /** What the sync engine remembers. The folder exists only once syncing has been set up. */
  val syncDir: Path = root.resolve("sync")

  private val mutableSaved =
    MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
  val saved: SharedFlow<Unit> = mutableSaved.asSharedFlow()

  private val mutableOutsideChanges = MutableStateFlow(0)
  val outsideChanges: StateFlow<Int> = mutableOutsideChanges.asStateFlow()

  /** Announces that a sync changed a file. */
  fun changedOutside() = mutableOutsideChanges.update { it + 1 }

  /** Announces that the app itself changed a file. */
  fun changed() {
    mutableSaved.tryEmit(Unit)
  }

  /**
   * Saves [text] for the app. A file that already says so is left alone, because its time tells the
   * sync engine when the owner last changed it.
   */
  fun save(target: Path, text: String) {
    if (readOrNull(target) == text) return
    write(target, text)
    changed()
  }

  /** Null when the file is missing or cannot be read. */
  fun readOrNull(file: Path): String? =
    try {
      if (Files.exists(file)) readText(file) else null
    } catch (_: IOException) {
      null
    }

  /**
   * Writes through a temp file in the same folder, so [target] is never half written. Every path
   * that writes a file comes through here, so this is where an older version's rack is kept first.
   *
   * @throws IOException when it cannot be written, or an older rack cannot be kept; [target] is
   *   then as it was.
   */
  fun write(target: Path, text: String, modifiedAtMillis: Long? = null) {
    if (target == root.resolve(RACK.fileName)) keepOlderRack(target, text)
    write(target, text.encodeToByteArray(), modifiedAtMillis)
  }

  /** Writes [bytes] as they are, and nothing else. */
  fun write(target: Path, bytes: ByteArray, modifiedAtMillis: Long?) {
    Files.createDirectories(target.parent)
    val temp = target.resolveSibling("${target.fileName}.tmp")
    try {
      Files.write(temp, bytes)
      modifiedAtMillis?.let { Files.setLastModifiedTime(temp, FileTime.fromMillis(it)) }
      Files.move(temp, target, ATOMIC_MOVE, REPLACE_EXISTING)
    } finally {
      Files.deleteIfExists(temp)
    }
  }

  private fun setAsideMark(fileName: String) = syncDir.resolve("$fileName.set-aside")

  /**
   * Remembers that [fileName] starts again from defaults, which must not win over a synced copy.
   */
  fun markSetAside(fileName: String) {
    if (Files.isDirectory(syncDir)) write(setAsideMark(fileName), "")
  }

  fun isSetAside(fileName: String): Boolean = Files.exists(setAsideMark(fileName))

  fun clearSetAside(fileName: String) {
    Files.deleteIfExists(setAsideMark(fileName))
  }
}
