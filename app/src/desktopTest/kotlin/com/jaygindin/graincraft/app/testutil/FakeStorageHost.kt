package com.jaygindin.graincraft.app.testutil

import com.jaygindin.graincraft.app.sync.CloudProvider
import com.jaygindin.graincraft.app.sync.LocalFile
import com.jaygindin.graincraft.app.sync.RemoteFiles
import com.jaygindin.graincraft.app.sync.StorageHost
import com.jaygindin.graincraft.app.sync.StorageSettings
import com.jaygindin.graincraft.app.sync.SyncClaim
import com.jaygindin.graincraft.app.sync.SyncStateStore
import com.jaygindin.graincraft.app.sync.auth.FakeTokenStore
import com.jaygindin.graincraft.app.sync.auth.Secret
import com.jaygindin.graincraft.app.sync.auth.SignIn
import com.jaygindin.graincraft.app.sync.auth.SignInResult
import com.jaygindin.graincraft.app.sync.auth.Tokens
import com.jaygindin.graincraft.core.design.DesignJson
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
