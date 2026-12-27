package com.jaygindin.graincraft.app.sync

import android.os.Build
import com.jaygindin.graincraft.app.data.FileWorkspaceStore
import com.jaygindin.graincraft.app.sync.auth.AccountGrants
import com.jaygindin.graincraft.app.sync.auth.GrantedSignIn
import com.jaygindin.graincraft.app.sync.auth.GrantedTokens
import com.jaygindin.graincraft.app.sync.auth.NothingToKeep
import com.jaygindin.graincraft.app.sync.auth.Tokens
import com.jaygindin.graincraft.app.sync.auth.providerHttpClient
import com.jaygindin.graincraft.app.sync.drive.GoogleDriveFiles
import io.ktor.client.engine.okhttp.OkHttp

/** Google Drive through the accounts on the device. Nothing is opened until it is used. */
private class GoogleDrive(private val grants: AccountGrants, private val clock: () -> Long) :
  CloudProvider {
  private val http by lazy { providerHttpClient(OkHttp) }

  override val signIn by lazy { GrantedSignIn(http, grants, clock) }

  override fun connect(account: String, latest: Tokens?): RemoteFiles =
    GoogleDriveFiles(http, GrantedTokens(grants, account, latest?.access), clock)
}

/** Syncing for the data folder of [store]. */
internal fun androidStorageHost(
  store: FileWorkspaceStore,
  grants: AccountGrants,
  clock: () -> Long,
): StorageHost =
  StoreStorageHost(store, Build.MODEL, NothingToKeep, provider = GoogleDrive(grants, clock))
