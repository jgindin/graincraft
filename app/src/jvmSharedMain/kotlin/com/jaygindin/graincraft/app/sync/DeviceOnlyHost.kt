package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.app.data.FileWorkspaceStore
import com.jaygindin.graincraft.app.sync.auth.Secret
import com.jaygindin.graincraft.app.sync.auth.TokenStore

/** For an app that cannot sign in to a storage service: [store]'s files stay on this device. */
internal class DeviceOnlyHost(
  private val store: FileWorkspaceStore,
  override val computerName: String,
) : StorageHost {
  override val files: SyncedFiles = store.synced
  override val tokens: TokenStore = NoTokens
  override val provider: CloudProvider? = null

  override suspend fun load(): StorageSettings = store.loadStorage()

  override suspend fun save(settings: StorageSettings) = store.saveStorage(settings)

  override fun states(account: String): SyncStateStore = store.syncState(account)

  override suspend fun claim(): SyncClaim? = null
}

/** There is never a sign-in to keep. */
private object NoTokens : TokenStore {
  override suspend fun load(account: String): Secret? = null

  override suspend fun save(account: String, refresh: Secret) =
    error("This app cannot sign in, so it has nowhere to keep one")

  override suspend fun clear(account: String) = Unit

  override suspend fun isInFile(account: String): Boolean = false
}
