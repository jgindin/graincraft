package com.jaygindin.graincraft.app.sync

/**
 * A file in the app's folder at the provider.
 *
 * @param path the same path the file has in the data folder.
 * @param version changes with every write; only equality means anything.
 * @param changedAtMillis when the owner changed it, by the clock of the device they did it on.
 * @param history the ids of the writes this version was built on, newest first and its own
 *   included, or null when the provider itself refuses a write over a changed file.
 * @param device the name of the device that wrote it, when the provider can say.
 */
data class RemoteFile(
  val path: String,
  val version: String,
  val changedAtMillis: Long,
  val history: List<String>?,
  val device: String?,
)

/** Everything in the app's folder; [folderExists] is false when there is no such folder. */
data class Listing(val files: List<RemoteFile>, val folderExists: Boolean)

/** What a write records beside the contents, as in [RemoteFile]. */
data class WriteInfo(val history: List<String>, val device: String, val changedAtMillis: Long)

sealed interface WriteResult {
  data class Written(val file: RemoteFile) : WriteResult

  /** The file was no longer the expected one, and nothing was written. */
  data object ChangedMeanwhile : WriteResult
}

enum class RemoteProblem {
  OFFLINE,
  SIGN_IN,
  FULL,
  OTHER,
}

/** A call that did not succeed. It carries no response text, which could hold something secret. */
class RemoteException(val problem: RemoteProblem) : Exception("Remote storage: $problem")

/**
 * A place that keeps the synced files, such as Google Drive. It only moves files; everything about
 * what they mean is the engine's. Every call throws [RemoteException] when it cannot be done.
 */
interface RemoteFiles {
  suspend fun list(): Listing

  suspend fun read(file: RemoteFile): String

  /** Writes [path] if it is still [expected]; null means that it must not exist yet. */
  suspend fun write(
    path: String,
    text: String,
    expected: RemoteFile?,
    info: WriteInfo,
  ): WriteResult

  /** Deletes [file] recoverably if it has not changed; false when it has. */
  suspend fun delete(file: RemoteFile): Boolean
}
