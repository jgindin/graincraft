package com.gindin.graincraft.app.testutil

import com.gindin.graincraft.app.data.StoreNotices
import com.gindin.graincraft.app.sync.CloudProvider
import com.gindin.graincraft.app.sync.LocalFile
import com.gindin.graincraft.app.sync.RemoteFiles
import com.gindin.graincraft.app.sync.StorageHost
import com.gindin.graincraft.app.sync.StorageSettings
import com.gindin.graincraft.app.sync.SyncClaim
import com.gindin.graincraft.app.sync.SyncStateStore
import com.gindin.graincraft.app.sync.auth.FakeTokenStore
import com.gindin.graincraft.app.sync.auth.Secret
import com.gindin.graincraft.app.sync.auth.SignIn
import com.gindin.graincraft.app.sync.auth.SignInResult
import com.gindin.graincraft.app.sync.auth.Tokens
import com.gindin.graincraft.core.design.DesignJson
import kotlinx.coroutines.CompletableDeferred

const val OWNER = "owner@example.com"

fun signedInAs(account: String) =
  SignInResult.SignedIn(
    account,
    refresh = Secret("refresh-$account"),
    Tokens(Secret("access"), Secret("refresh-$account"), Long.MAX_VALUE),
  )

/** A computer called "Laptop" and a cloud with one folder for each account, in memory. */
class FakeStorageHost(registered: Boolean = true) : StorageHost, CloudProvider {
  var saved = StorageSettings()

  /** When set, saving the settings throws it, as a failing disk would. */
  var saveFailure: Exception? = null
  override val notices = StoreNotices()

  /** What the browser comes back with; complete it to finish signing in. */
  var browser = CompletableDeferred<SignInResult>()
  var signIns = 0

  /** False while another running copy of the app has the data folder. */
  var claimable = true
  val claims = mutableListOf<SyncClaim>()

  val remotes = mutableMapOf<String, InMemoryRemote>()
  val states = mutableMapOf<String, InMemoryState>()

  override val computerName = "Laptop"
  override val files = InMemoryFiles()
  override val tokens = FakeTokenStore()
  override val provider: CloudProvider? = takeIf { registered }

  override val signIn = SignIn {
    signIns++
    browser.await()
  }

  fun remote(account: String = OWNER) =
    remotes.getOrPut(account) { InMemoryRemote(refusesStaleWrites = false) }

  override fun connect(account: String, latest: Tokens?): RemoteFiles = remote(account)

  override suspend fun load() = saved

  override suspend fun save(settings: StorageSettings) {
    saveFailure?.let { throw it }
    saved = settings
  }

  override fun states(account: String): SyncStateStore =
    states.getOrPut(account) { InMemoryState() }

  override suspend fun claim(): SyncClaim? =
    if (claimable && claims.isEmpty()) SyncClaim { claims.clear() }.also { claims += it } else null

  /** A board on this computer. */
  fun boardHere(id: String, name: String) {
    files.files["designs/$id.graincraft.json"] =
      LocalFile(DesignJson.encode(syncedBoard(id, name)), 1)
  }

  /** A board in [account]'s folder. */
  fun boardThere(id: String, name: String, account: String = OWNER) {
    remote(account)
      .putByHand("designs/$id.graincraft.json", DesignJson.encode(syncedBoard(id, name)))
  }

  fun namesThere(account: String = OWNER): List<String> =
    remote(account).files.keys.map { it.substringAfter('/').substringBefore('.') }.sorted()
}
