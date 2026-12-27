package com.jaygindin.graincraft

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import com.jaygindin.graincraft.app.AppGraph
import com.jaygindin.graincraft.app.androidAppGraph
import com.jaygindin.graincraft.app.sync.GooglePlayGrants
import com.jaygindin.graincraft.app.sync.SyncWithTheApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds what outlives the activity, which Android builds again when the device is turned. */
class GrainCraftApplication : Application() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  val grants: GooglePlayGrants by lazy { GooglePlayGrants(this) }

  val graph: AppGraph by lazy {
    androidAppGraph(this, grants, scope).also {
      // The process's own lifecycle, which does not stop when the device is turned.
      ProcessLifecycleOwner.get().lifecycle.addObserver(SyncWithTheApp(it.storage.syncing, scope))
    }
  }
}
