package com.gindin.graincraft.app.sync

import com.gindin.graincraft.app.data.FileWorkspaceStore
import com.gindin.graincraft.app.platform.ExternalBrowser
import com.gindin.graincraft.app.sync.auth.CloudClients
import com.gindin.graincraft.app.sync.auth.GoogleAuth
import com.gindin.graincraft.app.sync.auth.OAuthClient
import com.gindin.graincraft.app.sync.auth.RefreshedTokens
import com.gindin.graincraft.app.sync.auth.TokenStore
import com.gindin.graincraft.app.sync.auth.Tokens
import com.gindin.graincraft.app.sync.auth.desktopHttpClient
import com.gindin.graincraft.app.sync.auth.desktopSignIn
import com.gindin.graincraft.app.sync.drive.GoogleDriveFiles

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
    GoogleDriveFiles(http, RefreshedTokens(auth, store, account, clock, latest), clock)
}

/** Syncing for the data folder of [store], if this build has a [client] to do it with. */
internal fun desktopStorageHost(
  store: FileWorkspaceStore,
  computerName: String,
  tokens: TokenStore,
  browser: ExternalBrowser,
  clock: () -> Long,
  client: OAuthClient? = CloudClients.google,
): StorageHost =
  StoreStorageHost(
    store,
    computerName,
    tokens,
    provider = client?.let { GoogleDrive(it, browser, tokens, clock) },
  )
