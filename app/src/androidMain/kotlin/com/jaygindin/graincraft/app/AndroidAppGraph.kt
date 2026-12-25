package com.jaygindin.graincraft.app

import android.content.Context
import android.os.Build
import com.jaygindin.graincraft.app.data.FileWorkspaceStore
import com.jaygindin.graincraft.app.platform.AndroidArgbImageFactory
import com.jaygindin.graincraft.app.platform.AndroidExternalBrowser
import com.jaygindin.graincraft.app.platform.AndroidFileDialogs
import com.jaygindin.graincraft.app.sync.DeviceOnlyHost
import com.jaygindin.graincraft.app.sync.Storage
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * The app's services on Android. Build it once for the whole app: two stores would not know of each
 * other's saves.
 */
fun androidAppGraph(context: Context): AppGraph {
  val clock = System::currentTimeMillis
  val newId = { UUID.randomUUID().toString() }
  // Its own folder, since libraries put files beside it.
  val store = FileWorkspaceStore(context.filesDir.resolve("workspace").toPath(), clock)
  val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  val storage = Storage(DeviceOnlyHost(store, Build.MODEL), clock, newId, scope)
  storage.start()
  return AppGraph(
    store = store,
    dialogs = AndroidFileDialogs(),
    browser = AndroidExternalBrowser(context.applicationContext),
    clock = clock,
    newId = newId,
    images = AndroidArgbImageFactory,
    storage = storage,
  )
}
