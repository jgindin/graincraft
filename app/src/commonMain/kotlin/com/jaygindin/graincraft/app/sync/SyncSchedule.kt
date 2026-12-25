package com.jaygindin.graincraft.app.sync

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val AFTER_SAVE = 5.seconds
private val BETWEEN_SYNCS = 5.minutes
private val FIRST_RETRY = 30.seconds
private val CLOSING = 5.seconds

/** The right to sync a data folder, which one running copy of the app has at a time. */
fun interface SyncClaim {
  fun release()
}

/**
 * When [engine] syncs: at the start, five seconds after the last save, every five minutes and when
 * asked. While the provider cannot be reached it tries again after 30 seconds, then after twice as
 * long each time, up to five minutes.
 *
 * @param saved the store's [SyncedFiles.saved].
 * @param claim asks for the data folder; null while another running copy of the app has it.
 */
class SyncSchedule(
  private val engine: SyncEngine,
  private val saved: SharedFlow<Unit>,
  private val claim: suspend () -> SyncClaim?,
) {
  private val requests = Channel<Unit>(Channel.CONFLATED)
  private var held: SyncClaim? = null

  // True until a sync shows otherwise: changes made offline may be left from the last run.
  private val unsent = MutableStateFlow(true)

  private val mutableElsewhere = MutableStateFlow(false)

  /** True while another running copy of the app syncs this folder, and so this one does not. */
  val elsewhere: StateFlow<Boolean> = mutableElsewhere.asStateFlow()

  /** Syncs until cancelled. Run it off the main thread: a sync reads and compares every board. */
  suspend fun run() {
    try {
      coroutineScope {
        // Listening before the first sync, so a save during it is not missed.
        launch(start = CoroutineStart.UNDISPATCHED) { followSaves() }
        repeatSyncs()
      }
    } finally {
      held?.release()
      held = null
    }
  }

  private suspend fun followSaves() {
    saved.collectLatest {
      unsent.value = true
      delay(AFTER_SAVE)
      syncNow()
    }
  }

  private suspend fun repeatSyncs() {
    var retry = FIRST_RETRY
    while (true) {
      sync()
      val failed =
        engine.status.value.let { it == SyncStatus.Waiting || it == SyncStatus.LocalFailure }
      val pause = if (failed) retry else BETWEEN_SYNCS
      retry = if (failed) minOf(retry * 2, BETWEEN_SYNCS) else FIRST_RETRY
      withTimeoutOrNull(pause) { requests.receive() }
    }
  }

  /** Asks for a sync now, or straight after the one that is running. */
  fun syncNow() {
    requests.trySend(Unit)
  }

  /** Sends what has not been sent before the app closes, but waits five seconds at most. */
  suspend fun finish() {
    if (!unsent.value) return
    // Apart from the caller, which must be able to stop waiting for a disk that does not answer.
    val last = CoroutineScope(currentCoroutineContext().minusKey(Job)).async { sync() }
    withTimeoutOrNull(CLOSING) { last.await() }
  }

  private suspend fun sync() {
    if (held == null) held = claim()
    mutableElsewhere.value = held == null
    if (held == null) return
    val before = unsent.value
    unsent.value = false
    var sent = false
    try {
      engine.sync()
      sent = engine.status.value is SyncStatus.UpToDate
    } finally {
      if (!sent && before) unsent.value = true
    }
  }
}
