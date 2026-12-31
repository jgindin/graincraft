package com.gindin.graincraft.app.sync

import com.gindin.graincraft.app.sync.auth.Tokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** @param elsewhere true while another running copy of the app syncs this device. */
data class SyncProgress(val status: SyncStatus = SyncStatus.Idle, val elsewhere: Boolean = false)

/** Syncs this device with one account at a time, or with none, in [scope]. */
class Syncing
internal constructor(
  private val host: StorageHost,
  private val device: SyncDevice,
  private val scope: CoroutineScope,
) {
  private class Running(val engine: SyncEngine, val schedule: SyncSchedule, val job: Job)

  private var running: Running? = null

  private val mutableProgress = MutableStateFlow(SyncProgress())
  val progress: StateFlow<SyncProgress> = mutableProgress.asStateFlow()

  // Kept until the screen that shows them is there, which a first sync may not wait for.
  private val mutableEvents = Channel<SyncEvent>(Channel.UNLIMITED)
  val events: Flow<SyncEvent> = mutableEvents.receiveAsFlow()

  internal fun engine(provider: CloudProvider, account: String, latest: Tokens?) =
    SyncEngine(host.files, provider.connect(account, latest), host.states(account), device)

  internal fun start(engine: SyncEngine) {
    val schedule = SyncSchedule(engine, host.files.saved, host::claim)
    val job = scope.launch {
      // Listening before the first sync, so nothing it reports is missed.
      launch(start = CoroutineStart.UNDISPATCHED) {
        engine.events.collect { mutableEvents.send(it) }
      }
      launch(start = CoroutineStart.UNDISPATCHED) { tellOnce(engine.status) }
      launch(start = CoroutineStart.UNDISPATCHED) {
        combine(engine.status, schedule.elsewhere, ::SyncProgress).collect {
          mutableProgress.value = it
        }
      }
      schedule.run()
    }
    running = Running(engine, schedule, job)
  }

  /**
   * Says once that syncing has stopped until the owner does something, however often it retries.
   */
  private suspend fun tellOnce(statuses: StateFlow<SyncStatus>) {
    var told: SyncStatus? = null
    statuses.collect { status ->
      when (status) {
        SyncStatus.SignInAgain,
        SyncStatus.StorageFull,
        SyncStatus.FolderMissing -> {
          if (told != status) mutableEvents.send(SyncEvent.Stopped(status))
          told = status
        }
        is SyncStatus.UpToDate -> told = null
        else -> {}
      }
    }
  }

  internal suspend fun stop() {
    running?.job?.cancelAndJoin()
    running = null
    mutableProgress.value = SyncProgress()
  }

  fun syncNow() {
    running?.schedule?.syncNow()
  }

  /** The owner's answer to [SyncStatus.FolderMissing]. */
  fun uploadAgain() {
    val now = running ?: return
    scope.launch {
      host.notices.attempt("upload your data again") {
        now.engine.uploadAgain()
        now.schedule.syncNow()
      }
    }
  }

  /** Sends what is waiting before the app closes, but does not hold it up for long. */
  suspend fun finish() {
    // Away from the caller, which may be the main thread.
    withContext(scope.coroutineContext.minusKey(Job)) { running?.schedule?.finish() }
  }
}
