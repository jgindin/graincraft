package com.jaygindin.graincraft.app.sync

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SyncStatus {
  /** Nothing has been synced since the app started. */
  data object Idle : SyncStatus

  data object Syncing : SyncStatus

  /** [problems] are the files that were left alone on both sides. */
  data class UpToDate(val atMillis: Long, val problems: List<FileProblem>) : SyncStatus

  /** Offline, or the provider is not answering; the changes wait here. */
  data object Waiting : SyncStatus

  data object SignInAgain : SyncStatus

  data object StorageFull : SyncStatus

  /**
   * The provider's folder, or every board in it, is gone; nothing is synced until the owner says.
   */
  data object FolderMissing : SyncStatus

  /** This device's own files could not be read or written. */
  data object LocalFailure : SyncStatus
}

// A pass that finds a file changing under it is repeated, but never for ever.
private const val MAX_PASSES = 5
private const val EVENT_BUFFER = 64

/**
 * Keeps this device's files and the provider's the same. The app only ever reads and writes its own
 * files; the engine compares them with the provider's and with what both last agreed on, and
 * combines what changed. Syncs never overlap.
 */
class SyncEngine(
  private val local: SyncedFiles,
  private val remote: RemoteFiles,
  private val states: SyncStateStore,
  private val device: SyncDevice,
) {
  private val lock = Mutex()
  private val mutableStatus = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
  val status: StateFlow<SyncStatus> = mutableStatus.asStateFlow()

  private val mutableEvents =
    MutableSharedFlow<SyncEvent>(
      extraBufferCapacity = EVENT_BUFFER,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
  val events: SharedFlow<SyncEvent> = mutableEvents.asSharedFlow()

  /** What [join] would do. Nothing is written. */
  suspend fun previewJoin(): JoinPreview {
    val here = local.snapshot()
    val listing = remote.list().files.associateBy { it.path }
    val shopThere = listing[SyncPaths.SHOP]?.let { remote.read(it) }
    val rackHere = here[SyncPaths.RACK]?.text
    val rackThere = listing[SyncPaths.RACK]?.let { remote.read(it) }
    val (differences, choice) =
      previewShop(
        here[SyncPaths.SHOP]?.text?.takeIf { isGood(it) },
        shopThere?.takeIf { isGood(it) },
      )
    return JoinPreview(
      boardsHere = here.keys.count(SyncPaths::isLiveDesign),
      boardsThere = listing.keys.count(SyncPaths::isLiveDesign),
      shopDifferences = differences,
      shopChoice = choice,
      rack = previewRack(rackHere?.takeIf(::isGoodRack), rackThere?.takeIf(::isGoodRack)),
    )
  }

  private fun isGood(shop: String) = local.health(SyncPaths.SHOP, shop) == FileHealth.GOOD

  private fun isGoodRack(rack: String) = local.health(SyncPaths.RACK, rack) == FileHealth.GOOD

  /** From the next sync on this device takes part, with [shop] if both sides have a profile. */
  suspend fun join(shop: ShopChoice) {
    lock.withLock { states.save(SyncState(joined = true, joining = shop)) }
  }

  /** The owner's answer to [SyncStatus.FolderMissing]: the next sync uploads everything afresh. */
  suspend fun uploadAgain() {
    lock.withLock { states.save(states.load().copy(agreed = emptyMap())) }
  }

  /** Does nothing until the device has joined. */
  suspend fun sync() {
    lock.withLock {
      var result = mutableStatus.value
      try {
        val memory = SyncMemory(states, states.load())
        if (memory.state.joined) {
          result = SyncStatus.Waiting
          mutableStatus.value = SyncStatus.Syncing
          result = passes(memory)
        }
      } catch (e: RemoteException) {
        result = statusOf(e.problem)
      } catch (_: LocalFilesException) {
        result = SyncStatus.LocalFailure
      } finally {
        // Also when cancelled, so the status never stays at Syncing.
        mutableStatus.value = result
      }
    }
  }

  private suspend fun passes(memory: SyncMemory): SyncStatus {
    var result: SyncStatus? = null
    var left = MAX_PASSES
    while (result == null && left-- > 0) result = onePass(memory)
    return result ?: SyncStatus.Waiting
  }

  /** Null when another pass is due. */
  private suspend fun onePass(memory: SyncMemory): SyncStatus? {
    val listing = remote.list()
    if (isFolderMissing(memory.state, listing)) return SyncStatus.FolderMissing
    val there = listing.files.associateBy { it.path }
    val pass = SyncPass(local, remote, device, local.snapshot(), there, memory)
    forgetIfEmptied(memory, pass)
    try {
      run(pass, memory.state)
    } finally {
      pass.events.forEach { mutableEvents.tryEmit(it) }
    }
    if (!pass.again) memory.update { it.copy(joining = null) }
    return if (pass.again) null else SyncStatus.UpToDate(device.clock(), pass.problems)
  }

  private suspend fun run(pass: SyncPass, state: SyncState) {
    val ids = pass.here.keys + pass.there.keys + state.agreed.values.map { it.file.path }
    for (id in ids.mapNotNull(SyncPaths::designId).distinct()) DesignSync(pass, id).run()
    for (kind in SettingsKind.entries) {
      // Whether a deleted wood goes depends on a rack that both sides agree on.
      if (kind == SettingsKind.WOODS && pass.again) continue
      SettingsSync(pass, kind, state.joining).run()
    }
  }

  /** Someone emptied the provider's folder; following that would empty every device. */
  private fun isFolderMissing(state: SyncState, listing: Listing): Boolean {
    val boards = state.liveBoards()
    val there = listing.files.mapNotNull { SyncPaths.designId(it.path) }.toSet()
    return (state.agreed.isNotEmpty() && !listing.folderExists) ||
      (boards.isNotEmpty() && boards.none { it in there })
  }

  /** This device's library was emptied outside the app; the boards come back from the provider. */
  private suspend fun forgetIfEmptied(memory: SyncMemory, pass: SyncPass) {
    val boards = memory.state.liveBoards()
    val here = pass.here.keys.mapNotNull(SyncPaths::designId).toSet()
    if (boards.isNotEmpty() && boards.none { it in here })
      memory.update { it.copy(agreed = it.agreed - boards) }
  }
}

private fun statusOf(problem: RemoteProblem): SyncStatus =
  when (problem) {
    RemoteProblem.SIGN_IN -> SyncStatus.SignInAgain
    RemoteProblem.FULL -> SyncStatus.StorageFull
    RemoteProblem.OFFLINE,
    RemoteProblem.OTHER -> SyncStatus.Waiting
  }

private fun SyncState.liveBoards(): Set<String> =
  agreed.filterValues { SyncPaths.isLiveDesign(it.file.path) }.keys
