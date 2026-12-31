package com.gindin.graincraft.app.data

import com.gindin.graincraft.app.sync.StorageSettings
import com.gindin.graincraft.app.sync.SyncClaim
import com.gindin.graincraft.app.sync.SyncStateStore
import com.gindin.graincraft.app.sync.SyncedFiles
import com.gindin.graincraft.app.sync.conflictCopyId
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.DesignDecode
import com.gindin.graincraft.core.design.DesignJson
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.sync.sameBoard
import com.gindin.graincraft.core.wood.WoodSpecies
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.attribute.FileTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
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

  internal val disk = Disk(this.root)
  private val lock = disk.lock

  // Settings files that could neither be read nor moved aside, and so are never written.
  private val blocked = mutableSetOf<String>()

  override val rootDescription: String = this.root.toString()

  override val notices = StoreNotices()

  override val outsideChanges: StateFlow<Int> = disk.outsideChanges

  /** The same files as the sync engine sees them. */
  val synced: SyncedFiles = DiskSyncedFiles(disk)

  /** Where the sync engine keeps what it agreed on with [account]. */
  fun syncState(account: String): SyncStateStore = DiskSyncState(disk, account)

  /** Claims the syncing of this folder; null while another running copy of the app has it. */
  suspend fun claimSync(): SyncClaim? = withContext(Dispatchers.IO) { claimFolder(disk.syncDir) }

  // Under the lock because Windows refuses to replace a file that is being read, which would fail a
  // sync.
  override suspend fun listDesigns(): List<StoredDesign> =
    withContext(Dispatchers.IO) {
      if (!Files.isDirectory(designsDir)) return@withContext emptyList()
      val stored = lock.withLock {
        Files.newDirectoryStream(designsDir, "*$DESIGN_SUFFIX").use { dir ->
          dir.filter { Files.isRegularFile(it) }.map { readDesign(it) }
        }
      }
      val readable =
        stored.filterIsInstance<StoredDesign.Readable>().sortedByDescending {
          it.design.updatedAtMillis
        }
      val unreadable = stored.filterIsInstance<StoredDesign.Unreadable>().sortedBy { it.fileName }
      readable + unreadable
    }

  override suspend fun saveDesign(design: BoardDesign, basedOn: BoardDesign?): Boolean {
    val target = designsDir.resolve(designFileName(design.id))
    return withContext(Dispatchers.IO) {
      lock.withLock {
        val existing = if (Files.exists(target)) decodeToReplace(target) else null
        check(existing !is DesignDecode.NewerSchema) {
          "${target.fileName} was made by a newer GrainCraft Studio and is not overwritten"
        }
        val current = (existing as? DesignDecode.Ok)?.design
        check(current == null || current.id == design.id) {
          "${target.fileName} holds another design and is not overwritten"
        }
        val expected = basedOn == null || current == null || current.sameBoard(basedOn)
        if (expected) {
          if (existing is DesignDecode.Invalid) {
            val kept = setAside(target, design.id, clock())
            notices.add("Couldn't read the file of “${design.name}”; it was kept as $kept")
          }
          disk.save(target, DesignJson.encode(design))
          if (basedOn != null && current == null) replaceTrashed(basedOn)
        }
        expected
      }
    }
  }

  /**
   * Clears the trash of a design that is in the library again, because an edit outlived its
   * deletion or its file was imported once more. A version other than [known] stays there under an
   * id of its own.
   */
  private fun replaceTrashed(known: BoardDesign) {
    val file = trashDir.resolve(designFileName(known.id))
    val trashed = (decodeOrNull(file) as? DesignDecode.Ok)?.design ?: return
    if (!trashed.sameBoard(known)) {
      val copy = trashed.copy(id = conflictCopyId(trashed))
      val trashedAt = Files.getLastModifiedTime(file).toMillis()
      disk.write(trashDir.resolve(designFileName(copy.id)), DesignJson.encode(copy), trashedAt)
    }
    Files.deleteIfExists(file)
  }

  override suspend fun trashDesign(id: String) {
    val name = designFileName(id)
    val live = designsDir.resolve(name)
    move(
      live,
      trashDir.resolve(name),
      "The trash already holds $name",
      before = { (decodeOrNull(live) as? DesignDecode.Ok)?.let { replaceTrashed(it.design) } },
    ) {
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

  override suspend fun saveShopProfile(p: ShopProfile, basedOn: ShopProfile?): ShopProfile =
    save(SHOP_PROFILE, p, basedOn)

  override suspend fun loadCustomWoods(): List<WoodSpecies> = load(CUSTOM_WOODS)

  override suspend fun saveCustomWoods(
    w: List<WoodSpecies>,
    basedOn: List<WoodSpecies>?,
  ): List<WoodSpecies> = save(CUSTOM_WOODS, w, basedOn)

  override suspend fun loadSettings(): AppSettings {
    val split = withContext(Dispatchers.IO) { Files.exists(root.resolve(DEVICE.fileName)) }
    if (!split) return load(COMBINED_SETTINGS)
    val shared = load(SETTINGS)
    val device = load(DEVICE)
    return AppSettings(shared.units, shared.precision, device.theme, device.window)
  }

  override suspend fun saveSettings(s: AppSettings, basedOn: AppSettings?): AppSettings {
    // The device file goes first: until it exists, the settings file may hold the only copy of the
    // theme and window.
    changeDevice { it.copy(theme = s.theme, window = s.window) }
    val before = basedOn?.let { SharedSettings(it.units, it.precision) }
    val shared = save(SETTINGS, SharedSettings(s.units, s.precision), before)
    return s.copy(units = shared.units, precision = shared.precision)
  }

  suspend fun loadStorage(): StorageSettings =
    load(DEVICE).let { StorageSettings(it.account, it.deviceName) }

  suspend fun saveStorage(s: StorageSettings) = changeDevice {
    it.copy(account = s.account, deviceName = s.deviceName)
  }

  private suspend fun changeDevice(change: (DeviceSettings) -> DeviceSettings) =
    withContext(Dispatchers.IO) {
      lock.withLock {
        textToReplace(DEVICE)
        if (DEVICE.fileName !in blocked) {
          disk.save(root.resolve(DEVICE.fileName), DEVICE.encode(change(disk.deviceSettings())))
        }
      }
    }

  // The rack never goes through load(), which sets a bad file aside: an empty rack in its place
  // would hand out labels already pencilled on boards.
  override suspend fun loadRack(): RackLoad =
    withContext(Dispatchers.IO) { lock.withLock { disk.readRack() } }

  override suspend fun saveRack(rack: Rack, basedOn: Rack?): Rack =
    withContext(Dispatchers.IO) {
      lock.withLock {
        val found = disk.readRack()
        check(found is RackLoad.Ready) { "${RACK.fileName} can't be read and is not overwritten" }
        val file = root.resolve(RACK.fileName)
        val combined = basedOn?.let { RACK.combine(rack, it, disk.readOrNull(file)) }
        disk.save(file, combined ?: RACK.encode(rack))
        combined?.let(RACK::decode) ?: rack
      }
    }

  override suspend fun startNewRack(): String =
    withContext(Dispatchers.IO) {
      lock.withLock {
        check(disk.readRack() is RackLoad.Unreadable) { "${RACK.fileName} is not unreadable" }
        val file = root.resolve(RACK.fileName)
        val kept = setAside(file, RACK.stem, clock())
        // The next sync brings back the pieces that another device has.
        disk.changed()
        kept
      }
    }

  /**
   * Runs [before], moves [from] to [to] unless [to] exists, then runs [after] on the moved file.
   */
  private suspend fun move(
    from: Path,
    to: Path,
    clash: String,
    before: () -> Unit = {},
    after: (Path) -> Unit,
  ) {
    withContext(Dispatchers.IO) {
      lock.withLock {
        if (!Files.exists(from)) return@withLock
        before()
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
            readText(file)
          } catch (_: IOException) {
            null
          }
        text?.let { kind.decode(it) } ?: kind.default().also { keepAside(file, kind) }
      }
    }

  private fun keepAside(file: Path, kind: SettingsFile<*>) {
    val notice =
      try {
        disk.markSetAside(kind.fileName)
        "Couldn't read your ${kind.label}; it was kept as ${setAside(file, kind.stem, clock())}"
      } catch (_: IOException) {
        // It cannot be moved, so it must not be written over either.
        blocked += kind.fileName
        "Couldn't read your ${kind.label} (${file.fileName}); changes to it won't be saved"
      }
    notices.add(notice)
  }

  /**
   * The text a save is about to replace; null when there is none. A file that was damaged since it
   * was loaded is set aside.
   *
   * @throws IOException when the file cannot be read now. It may be fine, so it is left alone.
   */
  private fun textToReplace(kind: SettingsFile<*>): String? {
    val file = root.resolve(kind.fileName)
    if (kind.fileName in blocked || !Files.exists(file)) return null
    val text = textOrDamaged(file)?.takeIf { kind.decode(it) != null }
    if (text == null) keepAside(file, kind)
    return text
  }

  /** Returns what was written, which is [value] unless the file no longer held [basedOn]. */
  private suspend fun <T> save(kind: SettingsFile<T>, value: T, basedOn: T?): T =
    withContext(Dispatchers.IO) {
      lock.withLock {
        val current = textToReplace(kind)
        if (kind.fileName in blocked) return@withLock value
        val file = root.resolve(kind.fileName)
        val combined = basedOn?.let { kind.combine(value, it, current) }
        disk.save(file, combined ?: kind.encode(value))
        combined?.let(kind::decode) ?: value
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

/** Renames the unusable [file] out of the way, and returns its new name. */
private fun setAside(file: Path, stem: String, nowMillis: Long): String {
  val kept = "$stem.unreadable-$nowMillis.json"
  Files.move(file, file.resolveSibling(kept), ATOMIC_MOVE)
  return kept
}

/**
 * The text of [file], or null when it is not text.
 *
 * @throws IOException when it cannot be read.
 */
private fun textOrDamaged(file: Path): String? =
  try {
    readText(file)
  } catch (_: CharacterCodingException) {
    null
  }

/** As [decodeOrNull], but a file that cannot be read now, and may be fine, fails the save. */
private fun decodeToReplace(file: Path): DesignDecode =
  textOrDamaged(file)?.let(DesignJson::decode) ?: DesignDecode.Invalid("The file is not text")

/** Null when the file cannot be read at all. */
private fun decodeOrNull(file: Path): DesignDecode? =
  try {
    DesignJson.decode(readText(file))
  } catch (_: IOException) {
    null
  }

// Ids become file names, so anything that could leave the folder is refused.
private fun designFileName(id: String): String {
  require(isValidDesignId(id)) { "Not a valid design id: $id" }
  return "$id$DESIGN_SUFFIX"
}

/** From the older settings file, which held the theme and window, until there is a newer one. */
private fun Disk.deviceSettings(): DeviceSettings {
  val file = root.resolve(DEVICE.fileName)
  if (Files.exists(file)) return readOrNull(file)?.let(DEVICE::decode) ?: DeviceSettings()
  val combined = readOrNull(root.resolve(SETTINGS.fileName))?.let(COMBINED_SETTINGS::decode)
  return combined?.let { DeviceSettings(it.theme, it.window) } ?: DeviceSettings()
}
