package com.jaygindin.graincraft.app.data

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
 * @param initial what is shown until the first read.
 * @param outsideChanges the store's [WorkspaceStore.outsideChanges].
 * @param save writes the first value, which was changed from the second, and returns what is
 *   stored.
 */
internal class StoredValue<T>(
  initial: T,
  private val scope: CoroutineScope,
  outsideChanges: StateFlow<Int>,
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
        read()
        firstRead.complete(Unit)
      }
    }
  }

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

  /** Shows [value] at once and saves it; the job ends when it is saved. */
  fun update(value: T): Job {
    state.value = value
    return scope.launch { write() }
  }

  /** Applies [change] once the stored value has been read, and returns when it is saved. */
  suspend fun updateAndWait(change: (T) -> T) {
    firstRead.await()
    state.value = change(state.value)
    write()
  }

  private suspend fun write() {
    saving.withLock {
      val sent = state.value
      val written = save(sent, stored)
      stored = sent
      if (state.value == sent) keep(written)
    }
  }
}
