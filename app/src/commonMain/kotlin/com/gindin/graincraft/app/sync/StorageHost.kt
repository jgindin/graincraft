package com.gindin.graincraft.app.sync

import com.gindin.graincraft.app.data.StoreNotices
import com.gindin.graincraft.app.sync.auth.SignIn
import com.gindin.graincraft.app.sync.auth.TokenStore
import com.gindin.graincraft.app.sync.auth.Tokens

/**
 * What this device remembers about where its data is kept. It is never synced.
 *
 * @param account the Google account to sync with, or null for this computer only.
 * @param deviceName the name the owner gave this device, or null for the computer's own.
 */
data class StorageSettings(val account: String? = null, val deviceName: String? = null)

/** A storage service that this build is registered with. */
interface CloudProvider {
  val signIn: SignIn

  /**
   * The app's folder in [account].
   *
   * @param latest the tokens of a sign-in that just happened, which may not be stored yet.
   */
  fun connect(account: String, latest: Tokens?): RemoteFiles
}

/** What syncing needs from the platform. */
interface StorageHost {
  val computerName: String
  val files: SyncedFiles

  /** Where the user is told that something could not be saved. */
  val notices: StoreNotices
  val tokens: TokenStore

  /** Null when this build is not registered with Google. */
  val provider: CloudProvider?

  suspend fun load(): StorageSettings

  suspend fun save(settings: StorageSettings)

  fun states(account: String): SyncStateStore

  /** Asks for the data folder; null while another running copy of the app syncs it. */
  suspend fun claim(): SyncClaim?
}
