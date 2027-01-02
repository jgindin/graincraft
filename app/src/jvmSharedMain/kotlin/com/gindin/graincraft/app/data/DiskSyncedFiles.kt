package com.gindin.graincraft.app.data

import com.gindin.graincraft.app.sync.FileHealth
import com.gindin.graincraft.app.sync.LocalFile
import com.gindin.graincraft.app.sync.LocalFilesException
import com.gindin.graincraft.app.sync.SyncPaths
import com.gindin.graincraft.app.sync.SyncState
import com.gindin.graincraft.app.sync.SyncStateStore
import com.gindin.graincraft.app.sync.SyncedFiles
import com.gindin.graincraft.app.sync.contentId
import com.gindin.graincraft.core.design.DesignDecode
import com.gindin.graincraft.core.design.DesignJson
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private val SYNCED_SETTINGS =
  listOf(SHOP_PROFILE, CUSTOM_WOODS, SETTINGS, RACK).associateBy { it.fileName }

/** Runs [action] alone on the data folder, away from the main thread. */
private suspend fun <T> Disk.use(action: () -> T): T =
  withContext(Dispatchers.IO) {
    lock.withLock {
      try {
        action()
      } catch (e: IOException) {
        throw LocalFilesException(e)
      }
    }
  }

/** The synced files in the data folder, under the same lock as the app's own saves. */
internal class DiskSyncedFiles(private val disk: Disk) : SyncedFiles {
  override val saved: SharedFlow<Unit> = disk.saved

  override suspend fun snapshot(): Map<String, LocalFile> = disk.use {
    splitSettings()
    val paths = listOf("designs", "trash").flatMap(::designsIn) + SYNCED_SETTINGS.keys
    paths
      .associateWith { disk.root.resolve(it) }
      .filterValues { Files.exists(it) }
      .mapValues { (path, file) -> localFile(path, file) }
  }

  private fun localFile(path: String, file: Path) =
    LocalFile(
      // Empty text is no file of the app's, so a file that cannot be read counts as damaged.
      disk.readOrNull(file).orEmpty(),
      Files.getLastModifiedTime(file).toMillis(),
      disk.isSetAside(path),
    )

  private fun designsIn(folder: String): List<String> {
    val directory = disk.root.resolve(folder)
    if (!Files.isDirectory(directory)) return emptyList()
    return Files.newDirectoryStream(directory).use { files ->
      files.map { "$folder/${it.fileName}" }.filter { SyncPaths.designId(it) != null }
    }
  }

  /** Moves the theme and window out of an older settings file before other devices replace it. */
  private fun splitSettings() {
    val device = disk.root.resolve(DEVICE.fileName)
    if (Files.exists(device)) return
    val text = disk.readOrNull(disk.root.resolve(SETTINGS.fileName))
    text?.let(COMBINED_SETTINGS::decode)?.let {
      disk.write(device, DEVICE.encode(DeviceSettings(it.theme, it.window)))
    }
  }

  override suspend fun replace(
    path: String,
    expected: String?,
    text: String?,
    changedAtMillis: Long,
  ): Boolean {
    require(SyncPaths.designId(path) != null || path in SYNCED_SETTINGS) { "Not synced: $path" }
    return disk.use {
      val file = disk.root.resolve(path)
      val current = if (Files.exists(file)) disk.readOrNull(file).orEmpty() else null
      val same = current == expected
      if (same) {
        if (text == null) Files.deleteIfExists(file) else disk.write(file, text, changedAtMillis)
        disk.clearSetAside(path)
        disk.changedOutside()
      }
      same
    }
  }

  override suspend fun keepBeside(name: String, text: String) {
    disk.use { disk.write(disk.root.resolve(name), text) }
  }

  override fun health(path: String, text: String): FileHealth =
    SYNCED_SETTINGS[path]?.health(text) ?: designHealth(path, text)

  private fun designHealth(path: String, text: String): FileHealth =
    when (val decoded = DesignJson.decode(text)) {
      // The file name is the design's identity, here as in the store.
      is DesignDecode.Ok ->
        if (decoded.design.id == SyncPaths.designId(path)) FileHealth.GOOD else FileHealth.DAMAGED
      is DesignDecode.NewerSchema -> FileHealth.NEWER
      is DesignDecode.Invalid -> FileHealth.DAMAGED
    }
}

/** The engine's memory for one account, in the data folder but never synced itself. */
internal class DiskSyncState(private val disk: Disk, account: String) : SyncStateStore {
  // Named by a digest, so the account's address is not left in a file name.
  private val file = disk.syncDir.resolve("${contentId(account)}.json")

  override suspend fun load(): SyncState = disk.use {
    // Joining again only compares every file afresh.
    val state = disk.readOrNull(file)?.let(::syncStateIn) ?: SyncState()
    disk.readOrNull(disk.root.resolve(RACK.fileName))?.let(state::beside) ?: state
  }

  override suspend fun save(state: SyncState) {
    disk.use { disk.write(file, STATE_JSON.encodeToString(SyncState.serializer(), state)) }
  }
}

private val STATE_JSON = Json { ignoreUnknownKeys = true }

/** Null when [text] can't be read as one. */
private fun syncStateIn(text: String): SyncState? =
  try {
    STATE_JSON.decodeFromString(SyncState.serializer(), text)
  } catch (_: IllegalArgumentException) {
    null
  }

/**
 * What still counts as agreed beside this device's [rack]. One of an older schema than the agreed
 * rack is from before it, as when the owner went back to an older version of the app. Taken as the
 * newest changes to what was agreed, it would undo on every device what was done since. With no
 * rack agreed the two are combined as on joining.
 */
private fun SyncState.beside(rack: String): SyncState {
  val here = RACK.versionIn(rack)
  val then = agreed[SyncPaths.RACK]?.let { RACK.versionIn(it.file.text) }
  val isOlder = here != null && then != null && here < then
  return if (isOlder) copy(agreed = agreed - SyncPaths.RACK) else this
}

/**
 * Keeps in what is remembered of every account only what counts [beside] the older [rack], for when
 * it is about to be replaced by one that no longer tells how old its list is.
 */
internal fun Disk.forgetNewerThan(rack: String) {
  if (!Files.isDirectory(syncDir)) return
  val files = Files.newDirectoryStream(syncDir, "*.json").use { it.toList() }
  for (file in files) {
    val state = readOrNull(file)?.let(::syncStateIn) ?: continue
    val left = state.beside(rack)
    if (left != state) write(file, STATE_JSON.encodeToString(SyncState.serializer(), left))
  }
}
