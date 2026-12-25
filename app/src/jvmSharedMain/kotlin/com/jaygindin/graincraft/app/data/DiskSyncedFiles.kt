package com.jaygindin.graincraft.app.data

import com.jaygindin.graincraft.app.sync.FileHealth
import com.jaygindin.graincraft.app.sync.LocalFile
import com.jaygindin.graincraft.app.sync.LocalFilesException
import com.jaygindin.graincraft.app.sync.SyncPaths
import com.jaygindin.graincraft.app.sync.SyncState
import com.jaygindin.graincraft.app.sync.SyncStateStore
import com.jaygindin.graincraft.app.sync.SyncedFiles
import com.jaygindin.graincraft.app.sync.contentId
import com.jaygindin.graincraft.core.design.DesignDecode
import com.jaygindin.graincraft.core.design.DesignJson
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
  private val json = Json { ignoreUnknownKeys = true }

  override suspend fun load(): SyncState = disk.use {
    val text = disk.readOrNull(file)
    try {
      text?.let { json.decodeFromString(SyncState.serializer(), it) } ?: SyncState()
    } catch (_: IllegalArgumentException) {
      // Joining again only compares every file afresh.
      SyncState()
    }
  }

  override suspend fun save(state: SyncState) {
    disk.use { disk.write(file, json.encodeToString(SyncState.serializer(), state)) }
  }
}
