package com.gindin.graincraft.app.testutil

import com.gindin.graincraft.app.sync.FileHealth
import com.gindin.graincraft.app.sync.LocalFile
import com.gindin.graincraft.app.sync.LocalFilesException
import com.gindin.graincraft.app.sync.RemoteFiles
import com.gindin.graincraft.app.sync.ShopChoice
import com.gindin.graincraft.app.sync.SyncDevice
import com.gindin.graincraft.app.sync.SyncEngine
import com.gindin.graincraft.app.sync.SyncEvent
import com.gindin.graincraft.app.sync.SyncPaths
import com.gindin.graincraft.app.sync.SyncState
import com.gindin.graincraft.app.sync.SyncStateStore
import com.gindin.graincraft.app.sync.SyncedFiles
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.DesignDecode
import com.gindin.graincraft.core.design.DesignJson
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.EdgeTreatments
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.stock.RACK_SCHEMA_VERSION
import com.gindin.graincraft.core.units.Length
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

fun syncedBoard(id: String, name: String, revision: Long = 1) =
  BoardDesign(
    id = id,
    name = name,
    revision = revision,
    updatedAtMillis = revision,
    grainMode = GrainMode.END_GRAIN,
    finished = Dimensions(Length.inches(16), Length.inches(12), Length.inches(1, 1, 2)),
    pattern = PatternSpec.Checkerboard("hard-maple", "black-walnut", Length.inches(1, 1, 2)),
    edges = EdgeTreatments(),
  )

/** A device's files in memory. */
class InMemoryFiles : SyncedFiles {
  val files = linkedMapOf<String, LocalFile>()
  val beside = linkedMapOf<String, String>()
  override val saved = MutableSharedFlow<Unit>()

  /** Runs once, before the next replace, as a save by the app during a sync would. */
  var beforeReplace: (() -> Unit)? = null

  override suspend fun snapshot(): Map<String, LocalFile> = files.toMap()

  override suspend fun replace(
    path: String,
    expected: String?,
    text: String?,
    changedAtMillis: Long,
  ): Boolean {
    beforeReplace?.also { beforeReplace = null }?.invoke()
    val same = files[path]?.text == expected
    if (same)
      if (text == null) files.remove(path) else files[path] = LocalFile(text, changedAtMillis)
    return same
  }

  override suspend fun keepBeside(name: String, text: String) {
    beside[name] = text
  }

  override fun health(path: String, text: String): FileHealth =
    if (SyncPaths.designId(path) != null)
      when (DesignJson.decode(text)) {
        is DesignDecode.Ok -> FileHealth.GOOD
        is DesignDecode.NewerSchema -> FileHealth.NEWER
        is DesignDecode.Invalid -> FileHealth.DAMAGED
      }
    else
      try {
        val root = Json.parseToJsonElement(text)
        val version = (root as? JsonObject)?.get("schemaVersion")?.jsonPrimitive?.int
        val newest = if (path == SyncPaths.RACK) RACK_SCHEMA_VERSION else 2
        if ((version ?: 1) > newest) FileHealth.NEWER else FileHealth.GOOD
      } catch (_: IllegalArgumentException) {
        FileHealth.DAMAGED
      }
}

class InMemoryState : SyncStateStore {
  var state = SyncState()
  var failing = false
  var savingFails = false

  override suspend fun load(): SyncState {
    if (failing) throw LocalFilesException(IOException())
    return state
  }

  override suspend fun save(state: SyncState) {
    if (savingFails) throw LocalFilesException(IOException("No space left on device"))
    this.state = state
  }
}

/** One of the owner's devices, with its own files, sharing [clock] with the others. */
class TestDevice(val name: String, remote: RemoteFiles, private val clock: () -> Long) {
  val files = InMemoryFiles()
  val states = InMemoryState()
  val events = mutableListOf<SyncEvent>()
  private var ids = 0
  val engine =
    SyncEngine(
      files,
      remote,
      states,
      SyncDevice({ name }, clock) { "$name${ids++}".padStart(8, '0') },
    )

  /** Keeps what the engine reports in [events] for as long as [scope] runs. */
  fun recordEvents(scope: CoroutineScope) {
    scope.launch(Dispatchers.Unconfined) { engine.events.collect { events += it } }
  }

  suspend fun join(shop: ShopChoice = ShopChoice.REMOTE) {
    engine.join(shop)
    engine.sync()
  }

  suspend fun sync() = engine.sync()

  fun put(path: String, text: String) {
    files.files[path] = LocalFile(text, clock())
  }

  fun save(id: String, boardName: String, revision: Long = clock()) =
    put(SyncPaths.design(id), DesignJson.encode(syncedBoard(id, boardName, revision)))

  fun trash(id: String) = move(SyncPaths.design(id), SyncPaths.trashed(id))

  fun restore(id: String) = move(SyncPaths.trashed(id), SyncPaths.design(id))

  fun purge(id: String) {
    files.files.remove(SyncPaths.trashed(id))
  }

  private fun move(from: String, to: String) = put(to, files.files.remove(from)!!.text)

  /** The names of the boards in the library, sorted. */
  val boards: List<String>
    get() = namesOf { SyncPaths.isLiveDesign(it) }

  val trashed: List<String>
    get() = namesOf { !SyncPaths.isLiveDesign(it) }

  private fun namesOf(place: (String) -> Boolean) =
    files.files
      .filterKeys { SyncPaths.designId(it) != null && place(it) }
      .values
      .mapNotNull { (DesignJson.decode(it.text) as? DesignDecode.Ok)?.design?.name }
      .sorted()
}
