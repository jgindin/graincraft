package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.core.stock.StockPiece
import com.jaygindin.graincraft.core.sync.FieldChoice

/** Something a sync did that the owner should hear about. */
sealed interface SyncEvent {
  /** Both devices had changed the board, so this device's version became a board of its own. */
  data class CopyKept(val originalId: String, val copyId: String, val copyName: String) : SyncEvent

  /**
   * Both devices had changed the same fields of [path]; [device] made the other change.
   *
   * @param keptHere true when this device's change was the newer one. Always false for a list of
   *   items.
   */
  data class FieldsChosen(
    val path: String,
    val choices: List<FieldChoice>,
    val device: String?,
    val keptHere: Boolean = false,
  ) : SyncEvent

  /** Two boards had one label, so [pieces] have a new one to pencil on them. */
  data class Relabelled(val pieces: List<StockPiece>) : SyncEvent

  /** Nothing is synced until the owner has done something about [status]. */
  data class Stopped(val status: SyncStatus) : SyncEvent
}

/** A file a sync left alone on both sides. */
data class FileProblem(val path: String, val health: FileHealth)

/**
 * @param name names the copies this device makes; the owner can change it at any time.
 * @param newId a fresh random id for a write.
 */
class SyncDevice(private val name: () -> String, val clock: () -> Long, val newId: () -> String) {
  val deviceName: String
    get() = name()
}

private const val HISTORY_LENGTH = 10
private const val WRITE_ID_LENGTH = 8

/** One look at both sides, and the steps that every kind of file shares. */
internal class SyncPass(
  val local: SyncedFiles,
  private val remote: RemoteFiles,
  val device: SyncDevice,
  val here: Map<String, LocalFile>,
  val there: Map<String, RemoteFile>,
  private val memory: SyncMemory,
) {
  /** True when something moved under the pass, or it made a new file, so another pass is due. */
  var again = false
  val events = mutableListOf<SyncEvent>()
  val problems = mutableListOf<FileProblem>()

  fun agreed(unit: String): Agreed? = memory.state.agreed[unit]

  /** The file's contents, without reading it again when they are the agreed ones. */
  suspend fun read(file: RemoteFile, agreed: Agreed?): String =
    if (agreed?.version == file.version && agreed.file.path == file.path) agreed.file.text
    else remote.read(file)

  /** False when the app cannot read the file, which leaves it alone on both sides. */
  fun isReadable(path: String, text: String): Boolean {
    val health = local.health(path, text)
    if (health != FileHealth.GOOD) problems += FileProblem(path, health)
    return health == FileHealth.GOOD
  }

  /**
   * Uploads [text] in place of [over] and remembers it as [unit]'s agreed version. False when the
   * file changed meanwhile.
   *
   * @param parents the history the new version was built on.
   */
  suspend fun upload(
    unit: String,
    text: FileText,
    over: RemoteFile?,
    replaced: FileText?,
    parents: List<String>?,
    changedAtMillis: Long,
  ): Boolean {
    val id = device.newId().take(WRITE_ID_LENGTH)
    val history = (listOf(id) + parents.orEmpty()).take(HISTORY_LENGTH)
    val info = WriteInfo(history, device.deviceName, changedAtMillis)
    val written = remote.write(text.path, text.text, over, info) as? WriteResult.Written
    if (written == null) {
      again = true
      return false
    }
    // Earlier writes still count while the new one stands on them.
    val earlier = agreed(unit)?.ownWrites.orEmpty().filter { it.id in history }
    val own = OwnWrite(id, device.clock(), replaced)
    remember(unit, Agreed(text, written.file.version, history, listOf(own) + earlier))
    return true
  }

  suspend fun delete(file: RemoteFile): Boolean = remote.delete(file).also { if (!it) again = true }

  /** Replaces a local file; false, asking for another pass, when the app saved it meanwhile. */
  suspend fun replace(path: String, text: String?, changedAtMillis: Long): Boolean =
    local.replace(path, here[path]?.text, text, changedAtMillis).also { if (!it) again = true }

  suspend fun remember(unit: String, agreed: Agreed?) {
    val all = memory.state.agreed
    memory.update { it.copy(agreed = if (agreed == null) all - unit else all + (unit to agreed)) }
  }

  /** Remembers a remote file taken as it is. */
  suspend fun rememberTaken(unit: String, file: RemoteFile, text: String) {
    // While this device's own write is still the newest, it can still be overwritten.
    val own = agreed(unit)?.takeIf { it.version == file.version }?.ownWrites.orEmpty()
    val taken = FileText(file.path, text)
    remember(unit, Agreed(taken, file.version, file.history.orEmpty(), own))
  }
}

/** The state in memory, written through on every change. */
internal class SyncMemory(private val store: SyncStateStore, state: SyncState) {
  var state = state
    private set

  suspend fun update(change: (SyncState) -> SyncState) {
    val next = change(state)
    if (next == state) return
    state = next
    store.save(next)
  }
}
