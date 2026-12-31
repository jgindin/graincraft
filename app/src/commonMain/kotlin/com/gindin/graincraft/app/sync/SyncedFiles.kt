package com.gindin.graincraft.app.sync

import kotlinx.coroutines.flow.SharedFlow

/**
 * A synced file on this device.
 *
 * @param setAside true when an earlier version of the file could not be read and was kept aside, so
 *   this one started from defaults the owner did not choose.
 */
data class LocalFile(val text: String, val changedAtMillis: Long, val setAside: Boolean = false)

enum class FileHealth {
  GOOD,
  /** Written by a newer version of the app. */
  NEWER,
  DAMAGED,
}

/** This device's files could not be read or written, for example because the disk is full. */
class LocalFilesException(cause: Throwable) : Exception(cause.message, cause)

/**
 * The files in the data folder that are synced, by their path in it. Each call is safe while the
 * app itself saves, and throws [LocalFilesException] when the disk fails.
 */
interface SyncedFiles {
  /** Emits after the app saves any synced file. */
  val saved: SharedFlow<Unit>

  /** A file that cannot be read is included with no text, so it never looks deleted. */
  suspend fun snapshot(): Map<String, LocalFile>

  /**
   * Replaces [path] with [text], or deletes it when that is null, unless the file is no longer
   * [expected] (null: it does not exist). Returns false, having changed nothing, if so.
   */
  suspend fun replace(
    path: String,
    expected: String?,
    text: String?,
    changedAtMillis: Long,
  ): Boolean

  /** Keeps [text] in the data folder under [name], which is not synced. */
  suspend fun keepBeside(name: String, text: String)

  /** Whether this version of the app can read [text] as the file at [path]. */
  fun health(path: String, text: String): FileHealth
}
