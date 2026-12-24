package com.jaygindin.graincraft.app.testutil

import com.jaygindin.graincraft.app.sync.Listing
import com.jaygindin.graincraft.app.sync.RemoteException
import com.jaygindin.graincraft.app.sync.RemoteFile
import com.jaygindin.graincraft.app.sync.RemoteFiles
import com.jaygindin.graincraft.app.sync.RemoteProblem
import com.jaygindin.graincraft.app.sync.WriteInfo
import com.jaygindin.graincraft.app.sync.WriteResult

/**
 * A provider's folder in memory.
 *
 * @param refusesStaleWrites true to check and write in one step, as Dropbox does; false to leave a
 *   gap between the two, as Google Drive does.
 */
class InMemoryRemote(private val refusesStaleWrites: Boolean) : RemoteFiles {
  val files = linkedMapOf<String, Pair<RemoteFile, String>>()
  var folderExists = false

  /** Runs once, in the gap between the next write's or delete's check and its effect. */
  var inTheGap: (suspend () -> Unit)? = null

  /** The number of the call from now that fails, counting from 1, and how. */
  var failAt: Int? = null
  var problem = RemoteProblem.OFFLINE

  var writes = 0
    private set

  private var versions = 0

  fun text(path: String): String? = files[path]?.second

  /** Puts a file there as a person using the provider's own website would. */
  fun putByHand(path: String, text: String, changedAtMillis: Long = 0) {
    folderExists = true
    val history = if (refusesStaleWrites) null else emptyList<String>()
    files[path] = RemoteFile(path, "v${++versions}", changedAtMillis, history, null) to text
  }

  private fun called() {
    val left = (failAt ?: return) - 1
    failAt = left.takeIf { it > 0 }
    if (left == 0) throw RemoteException(problem)
  }

  private suspend fun gap() {
    val action = inTheGap ?: return
    inTheGap = null
    action()
  }

  override suspend fun list(): Listing {
    called()
    return Listing(files.values.map { it.first }, folderExists)
  }

  override suspend fun read(file: RemoteFile): String {
    called()
    return files[file.path]?.second ?: throw RemoteException(RemoteProblem.OTHER)
  }

  override suspend fun write(
    path: String,
    text: String,
    expected: RemoteFile?,
    info: WriteInfo,
  ): WriteResult {
    called()
    if (refusesStaleWrites) gap()
    if (files[path]?.first?.version != expected?.version) return WriteResult.ChangedMeanwhile
    if (!refusesStaleWrites) gap()
    writes++
    folderExists = true
    val history = info.history.takeIf { !refusesStaleWrites }
    val written = RemoteFile(path, "v${++versions}", info.changedAtMillis, history, info.device)
    files[path] = written to text
    return WriteResult.Written(written)
  }

  override suspend fun delete(file: RemoteFile): Boolean {
    called()
    val same = files[file.path]?.first?.version == file.version
    if (same) {
      gap()
      files.remove(file.path)
    }
    return same
  }
}
