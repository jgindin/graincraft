package com.jaygindin.graincraft.app.data

import com.jaygindin.graincraft.app.sync.SyncStateStore
import com.jaygindin.graincraft.app.sync.SyncedFiles
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.DesignDecode
import com.jaygindin.graincraft.core.design.DesignJson
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.wood.WoodSpecies
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.attribute.FileTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val DESIGN_SUFFIX = ".graincraft.json"
private const val TRASH_MILLIS = 30L * 24 * 60 * 60 * 1000

/**
 * Stores everything as files under [root]. Writes go to a temp file in the same folder and are
 * renamed into place, and no operation overwrites a file it cannot read.
 */
class FileWorkspaceStore(root: Path, private val clock: () -> Long) : WorkspaceStore {
  private val root: Path = root.toAbsolutePath()
  private val designsDir = this.root.resolve("designs")
  private val trashDir = this.root.resolve("trash")

  private val disk = Disk(this.root)
  private val lock = disk.lock

  // Settings files that could neither be read nor moved aside, and so are never written.
  private val blocked = mutableSetOf<String>()

  override val rootDescription: String = this.root.toString()

  override val notices = StoreNotices()

  /** The same files as the sync engine sees them. */
  val synced: SyncedFiles = DiskSyncedFiles(disk)

  /** Where the sync engine keeps what it agreed on with [account]. */
  fun syncState(account: String): SyncStateStore = DiskSyncState(disk, account)

  override suspend fun listDesigns(): List<StoredDesign> =
    withContext(Dispatchers.IO) {
      if (!Files.isDirectory(designsDir)) return@withContext emptyList()
      val stored =
        Files.newDirectoryStream(designsDir, "*$DESIGN_SUFFIX").use { dir ->
          dir.filter { Files.isRegularFile(it) }.map { readDesign(it) }
        }
      val readable =
        stored.filterIsInstance<StoredDesign.Readable>().sortedByDescending {
          it.design.updatedAtMillis
        }
      val unreadable = stored.filterIsInstance<StoredDesign.Unreadable>().sortedBy { it.fileName }
      readable + unreadable
    }

  override suspend fun saveDesign(design: BoardDesign) {
    val target = designsDir.resolve(designFileName(design.id))
    withContext(Dispatchers.IO) {
      lock.withLock {
        if (Files.exists(target)) {
          val existing = decodeOrNull(target)
          check(existing !is DesignDecode.NewerSchema) {
            "${target.fileName} was made by a newer GrainCraft Studio and is not overwritten"
          }
          check(existing !is DesignDecode.Ok || existing.design.id == design.id) {
            "${target.fileName} holds another design and is not overwritten"
          }
        }
        disk.save(target, DesignJson.encode(design))
      }
    }
  }

  override suspend fun trashDesign(id: String) {
    val name = designFileName(id)
    move(designsDir.resolve(name), trashDir.resolve(name), "The trash already holds $name") {
      Files.setLastModifiedTime(it, FileTime.fromMillis(clock()))
    }
  }

  override suspend fun restoreDesign(id: String) {
    val name = designFileName(id)
    move(trashDir.resolve(name), designsDir.resolve(name), "A design $name already exists") {}
  }

  override suspend fun purgeTrash(nowMillis: Long) {
    withContext(Dispatchers.IO) {
      lock.withLock {
        if (!Files.isDirectory(trashDir)) return@withLock
        Files.newDirectoryStream(trashDir, "*$DESIGN_SUFFIX").use { dir ->
          for (file in dir) {
            val trashedAt = Files.getLastModifiedTime(file).toMillis()
            if (nowMillis - trashedAt > TRASH_MILLIS && Files.deleteIfExists(file)) disk.changed()
          }
        }
      }
    }
  }

  override suspend fun loadShopProfile(): ShopProfile = load(SHOP_PROFILE)

  override suspend fun saveShopProfile(p: ShopProfile) = save(SHOP_PROFILE, p)

  override suspend fun loadCustomWoods(): List<WoodSpecies> = load(CUSTOM_WOODS)

  override suspend fun saveCustomWoods(w: List<WoodSpecies>) = save(CUSTOM_WOODS, w)

  override suspend fun loadSettings(): AppSettings {
    val split = withContext(Dispatchers.IO) { Files.exists(root.resolve(DEVICE.fileName)) }
    if (!split) return load(COMBINED_SETTINGS)
    val shared = load(SETTINGS)
    val device = load(DEVICE)
    return AppSettings(shared.units, shared.precision, device.theme, device.window)
  }

  override suspend fun saveSettings(s: AppSettings) {
    // The device file goes first: until it exists, the settings file may hold the only copy of the
    // theme and window.
    save(DEVICE, DeviceSettings(s.theme, s.window))
    save(SETTINGS, SharedSettings(s.units, s.precision))
  }

  // The rack never goes through load(), which sets a bad file aside: an empty rack in its place
  // would hand out labels already pencilled on boards.
  override suspend fun loadRack(): RackLoad =
    withContext(Dispatchers.IO) { lock.withLock { readRack() } }

  override suspend fun saveRack(rack: Rack) {
    withContext(Dispatchers.IO) {
      lock.withLock {
        val found = readRack()
        check(found is RackLoad.Ready) { "${RACK.fileName} can't be read and is not overwritten" }
        // Not announced as a change, because the rack is not synced.
        disk.write(root.resolve(RACK.fileName), RACK.encode(rack))
      }
    }
  }

  override suspend fun startNewRack(): String =
    withContext(Dispatchers.IO) {
      lock.withLock {
        check(readRack() is RackLoad.Unreadable) { "${RACK.fileName} is not unreadable" }
        val file = root.resolve(RACK.fileName)
        val kept = file.resolveSibling("${RACK.stem}.unreadable-${clock()}.json")
        Files.move(file, kept, ATOMIC_MOVE)
        kept.fileName.toString()
      }
    }

  private fun readRack(): RackLoad {
    val file = root.resolve(RACK.fileName)
    if (!Files.exists(file)) return RackLoad.Ready(Rack())
    val text =
      try {
        Files.readString(file)
      } catch (_: IOException) {
        null
      }
    return when {
      text != null && RACK.isNewer(text) -> RackLoad.Newer
      else ->
        text?.let { RACK.decode(it) }?.let { RackLoad.Ready(it) }
          ?: RackLoad.Unreadable(RACK.fileName)
    }
  }

  /** Moves [from] to [to] unless [to] exists, then runs [after] on the moved file. */
  private suspend fun move(from: Path, to: Path, clash: String, after: (Path) -> Unit) {
    withContext(Dispatchers.IO) {
      lock.withLock {
        if (!Files.exists(from)) return@withLock
        // A rename would silently replace the target, so refuse first.
        check(!Files.exists(to)) { clash }
        Files.createDirectories(to.parent)
        Files.move(from, to, ATOMIC_MOVE)
        after(to)
        disk.changed()
      }
    }
  }

  /**
   * The file's value, or [SettingsFile.default] when it is missing. A file that cannot be read, or
   * that a newer version wrote, is renamed aside first, so the next save cannot overwrite it, and
   * the user is told where it went.
   */
  private suspend fun <T> load(kind: SettingsFile<T>): T =
    withContext(Dispatchers.IO) {
      lock.withLock {
        val file = root.resolve(kind.fileName)
        if (!Files.exists(file)) return@withLock kind.default()
        val text =
          try {
            Files.readString(file)
          } catch (_: IOException) {
            null
          }
        text?.let { kind.decode(it) } ?: kind.default().also { keepAside(file, kind) }
      }
    }

  private fun keepAside(file: Path, kind: SettingsFile<*>) {
    val kept = file.resolveSibling("${kind.stem}.unreadable-${clock()}.json")
    val notice =
      try {
        disk.markSetAside(kind.fileName)
        Files.move(file, kept, ATOMIC_MOVE)
        "Couldn't read your ${kind.label}; it was kept as ${kept.fileName}"
      } catch (_: IOException) {
        // It cannot be moved, so it must not be written over either.
        blocked += kind.fileName
        "Couldn't read your ${kind.label} (${file.fileName}); changes to it won't be saved"
      }
    notices.add(notice)
  }

  private suspend fun <T> save(kind: SettingsFile<T>, value: T) {
    withContext(Dispatchers.IO) {
      lock.withLock {
        if (kind.fileName in blocked) return@withLock
        disk.save(root.resolve(kind.fileName), kind.encode(value))
      }
    }
  }

  private fun readDesign(file: Path): StoredDesign {
    val name = file.fileName.toString()
    return when (val decoded = decodeOrNull(file)) {
      // The file name is the design's identity; a copy keeps the original's id inside it.
      is DesignDecode.Ok if name != "${decoded.design.id}$DESIGN_SUFFIX" ->
        StoredDesign.Unreadable(
          name,
          "Its id \"${decoded.design.id}\" does not match its file name, so it may be a copy " +
            "of another design. Import it to add it as a new design.",
        )
      is DesignDecode.Ok -> StoredDesign.Readable(name, decoded.design)
      is DesignDecode.NewerSchema ->
        StoredDesign.Unreadable(
          name,
          "made by a newer GrainCraft Studio (file version ${decoded.version})",
        )
      is DesignDecode.Invalid -> StoredDesign.Unreadable(name, decoded.reason)
      null -> StoredDesign.Unreadable(name, "The file could not be read")
    }
  }

  /** Null when the file cannot be read at all. */
  private fun decodeOrNull(file: Path): DesignDecode? =
    try {
      DesignJson.decode(Files.readString(file))
    } catch (_: IOException) {
      null
    }

  // Ids become file names, so anything that could leave the folder is refused.
  private fun designFileName(id: String): String {
    require(isValidDesignId(id)) { "Not a valid design id: $id" }
    return "$id$DESIGN_SUFFIX"
  }
}
