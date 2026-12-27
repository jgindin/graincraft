package com.jaygindin.graincraft.app.sync

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Syncs when the owner comes back to the app, and sends what is waiting when they leave it, because
 * Android stops an app that is out of sight whenever it likes.
 *
 * @param scope outlives the screens; off the main thread.
 */
class SyncWithTheApp(private val syncing: Syncing, private val scope: CoroutineScope) :
  DefaultLifecycleObserver {
  // Starting the app syncs already.
  private var left = false

  override fun onStart(owner: LifecycleOwner) {
    if (left) syncing.syncNow()
    left = false
  }

  override fun onStop(owner: LifecycleOwner) {
    left = true
    scope.launch { syncing.finish() }
  }
}
