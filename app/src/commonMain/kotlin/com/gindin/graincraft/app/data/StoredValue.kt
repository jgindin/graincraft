package com.gindin.graincraft.app.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A value a screen edits in memory and the store keeps: read at the start and after every change
 * from outside, and saved on every edit.
 *
 * A read or a save that fails is told in [notices]. A change that could not be saved stays in
 * memory, still based on the version it was made from, and is saved with the next one.
 *
 * @param initial what is shown until the first read.
 * @param outsideChanges the store's [WorkspaceStore.outsideChanges].
 * @param name the value as a notice calls it, such as "your shop setup".
 * @param save writes the first value, which was changed from the second, and returns what is
 *   stored.
 */
internal class StoredValue<T>(
  initial: T,
  private val scope: CoroutineScope,
  outsideChanges: StateFlow<Int>,
  private val notices: StoreNotices,
  private val name: String,
  private val load: suspend () -> T,
  private val save: suspend (T, T) -> T,
) {
  private val state = MutableStateFlow(initial)
  val value: StateFlow<T> = state.asStateFlow()

  // The stored value the one in memory was changed from.
  private var stored = initial

  // Saves queue in order, so a slow save never lands after a newer one.
  private val saving = Mutex()
  private val firstRead = CompletableDeferred<Unit>()

  init {
    scope.launch {
      outsideChanges.collect {
        notices.attempt("read $name") { read() }
        firstRead.complete(Unit)
      }
    }
  }

  /** Waits until the store has been read, or the read has failed. */
  suspend fun awaitFirstRead() = firstRead.await()

  /** Reads the store again, after something other than an edit changed it. */
  suspend fun read() {
    saving.withLock {
      val loaded = load()
      // An edit that is still to be saved is combined with the file when it is.
      if (state.value == stored) keep(loaded)
    }
  }

  private fun keep(value: T) {
    stored = value
    state.value = value
  }

  /** Shows [value] at once and saves it; the job ends when it is saved or has failed. */
  fun update(value: T): Job {
    state.value = value
    return scope.launch { write() }
  }

  /** Waits for the saves under way, then saves a change that an earlier save could not. */
  suspend fun flush() {
    val unsaved = saving.withLock { state.value != stored }
    if (unsaved) write()
  }

  /**
   * Applies [change] once the stored value has been read, and returns when it is saved or has
   * failed.
   */
  suspend fun updateAndWait(change: (T) -> T) {
    awaitFirstRead()
    state.value = change(state.value)
    write()
  }

  private suspend fun write() {
    saving.withLock {
      val sent = state.value
      val written =
        notices.attempt("save $name", " The app tries again with your next change.") {
          Saved(save(sent, stored))
        } ?: return
      stored = sent
      if (state.value == sent) keep(written.value)
    }
  }

  /** Tells a saved null from a failed save. */
  private class Saved<T>(val value: T)
}
