package com.gindin.graincraft.app.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.platform.Clock
import com.gindin.graincraft.core.stock.Rack
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow

/**
 * The one lumber rack of the app, so that a change made on one screen is seen on every other at
 * once, before it is saved. It follows the store, and every change to it is saved.
 *
 * It is a view model so that it lives as long as the app and keeps its changes when Android builds
 * the screens afresh.
 */
class SharedRack(
  private val store: RackStore,
  private val clock: Clock,
  private val newId: () -> String,
) : ViewModel() {
  private val stored =
    StoredValue<RackLoad?>(
      null,
      viewModelScope,
      store.outsideChanges,
      store.notices,
      "your lumber rack",
      store::loadRack,
      ::save,
    )

  /** What the store holds, with the changes still to be saved; null while loading. */
  val load: StateFlow<RackLoad?> = stored.value

  /** [load] once the store has been read; null when it could not be. */
  suspend fun loaded(): RackLoad? {
    stored.awaitFirstRead()
    return load.value
  }

  private suspend fun save(changed: RackLoad?, before: RackLoad?): RackLoad? =
    if (changed is RackLoad.Ready && before is RackLoad.Ready)
      RackLoad.Ready(store.saveRack(changed.rack, before.rack))
    else changed

  /**
   * Changes the rack and saves it. Only a rack that loaded can change: a newer or unreadable file
   * is never written. A change that a sync has just overtaken, such as removing a piece that was
   * removed on another device, is left out.
   *
   * @return true when the change is made and queued to be saved.
   */
  fun update(change: (Rack) -> Rack): Boolean {
    val next =
      (stored.value.value as? RackLoad.Ready)?.let {
        try {
          change(it.rack)
        } catch (_: IllegalArgumentException) {
          null
        }
      }
    if (next != null) stored.update(RackLoad.Ready(next))
    return next != null
  }

  /** The time a change is made at. */
  fun now(): Long = clock()

  /** An id for a new piece. */
  // `newId()` here would call this function itself, not the source of ids.
  fun newId(): String = newId.invoke()

  /**
   * Sets the unreadable rack file aside under a new name and starts an empty rack. It runs to the
   * end even if the caller is cancelled, as a screen is when it is left: a file set aside but not
   * read again would leave the rack locked.
   *
   * @return the name the old file was kept under, or null when the rack is not unreadable or the
   *   attempt failed, which a notice then says.
   */
  suspend fun startNew(): String? {
    if (stored.value.value !is RackLoad.Unreadable) return null
    return viewModelScope
      .async {
        store.notices.attempt("start a new rack") {
          val kept = store.startNewRack()
          stored.read()
          kept
        }
      }
      .await()
  }

  /** Waits for the last change to be written; the window calls this before it closes. */
  suspend fun flush() = stored.flush()
}
