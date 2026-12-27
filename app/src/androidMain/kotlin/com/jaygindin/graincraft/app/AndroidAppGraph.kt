package com.jaygindin.graincraft.app

import android.content.Context
import com.jaygindin.graincraft.app.data.FileWorkspaceStore
import com.jaygindin.graincraft.app.platform.AndroidArgbImageFactory
import com.jaygindin.graincraft.app.platform.AndroidExternalBrowser
import com.jaygindin.graincraft.app.platform.AndroidFileDialogs
import com.jaygindin.graincraft.app.sync.Storage
import com.jaygindin.graincraft.app.sync.androidStorageHost
import com.jaygindin.graincraft.app.sync.auth.AccountGrants
import java.util.UUID
import kotlinx.coroutines.CoroutineScope

/**
 * The app's services on Android. Build it once for the whole app: two stores would not know of each
 * other's saves.
 *
 * @param scope runs syncs for as long as the app does; off the main thread.
 */
fun androidAppGraph(
  context: Context,
  grants: AccountGrants,
  scope: CoroutineScope,
): AppGraph {
  val clock = System::currentTimeMillis
  val newId = { UUID.randomUUID().toString() }
  // Its own folder, since libraries put files beside it.
  val store = FileWorkspaceStore(context.filesDir.resolve("workspace").toPath(), clock)
  val storage = Storage(androidStorageHost(store, grants, clock), clock, newId, scope)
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
