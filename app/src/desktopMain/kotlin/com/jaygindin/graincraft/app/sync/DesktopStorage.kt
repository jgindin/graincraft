package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.app.data.FileWorkspaceStore
import com.jaygindin.graincraft.app.platform.ExternalBrowser
import com.jaygindin.graincraft.app.sync.auth.AccessTokens
import com.jaygindin.graincraft.app.sync.auth.CloudClients
import com.jaygindin.graincraft.app.sync.auth.GoogleAuth
import com.jaygindin.graincraft.app.sync.auth.OAuthClient
import com.jaygindin.graincraft.app.sync.auth.TokenStore
import com.jaygindin.graincraft.app.sync.auth.Tokens
import com.jaygindin.graincraft.app.sync.auth.desktopHttpClient
import com.jaygindin.graincraft.app.sync.auth.desktopSignIn
import com.jaygindin.graincraft.app.sync.drive.GoogleDriveFiles
import java.io.IOException

/** Google Drive for a build registered as [client]. Nothing is opened until it is used. */
private class GoogleDrive(
  client: OAuthClient,
  browser: ExternalBrowser,
  private val store: TokenStore,
  private val clock: () -> Long,
) : CloudProvider {
  private val http by lazy { desktopHttpClient() }
  private val auth by lazy { GoogleAuth(http, client, clock) }

  override val signIn by lazy { desktopSignIn(auth, browser) }

  override fun connect(account: String, latest: Tokens?): RemoteFiles =
    GoogleDriveFiles(http, AccessTokens(auth, store, account, clock, latest), clock)
}

/** Syncing for the data folder of [store]. */
internal class DesktopStorageHost(
  private val store: FileWorkspaceStore,
  override val computerName: String,
  override val tokens: TokenStore,
  browser: ExternalBrowser,
  clock: () -> Long,
  client: OAuthClient? = CloudClients.google,
) : StorageHost {
  override val files: SyncedFiles = store.synced
  override val provider: CloudProvider? = client?.let { GoogleDrive(it, browser, tokens, clock) }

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
