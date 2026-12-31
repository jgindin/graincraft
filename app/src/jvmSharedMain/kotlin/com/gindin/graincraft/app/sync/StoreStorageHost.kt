package com.gindin.graincraft.app.sync

import com.gindin.graincraft.app.data.FileWorkspaceStore
import com.gindin.graincraft.app.data.StoreNotices
import com.gindin.graincraft.app.sync.auth.TokenStore
import java.io.IOException

/** Syncing for the data folder of [store]. */
internal class StoreStorageHost(
  private val store: FileWorkspaceStore,
  override val computerName: String,
  override val tokens: TokenStore,
  override val provider: CloudProvider?,
) : StorageHost {
  override val files: SyncedFiles = store.synced
  override val notices: StoreNotices = store.notices

  override suspend fun load(): StorageSettings = store.loadStorage()

  override suspend fun save(settings: StorageSettings) = store.saveStorage(settings)

  override fun states(account: String): SyncStateStore = store.syncState(account)

  // A folder that cannot be written now is tried again, as one that another copy has.
  override suspend fun claim(): SyncClaim? =
    try {
      store.claimSync()
    } catch (_: IOException) {
      null
    }
}
