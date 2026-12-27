package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.app.data.FileWorkspaceStore
import com.jaygindin.graincraft.app.sync.auth.NothingToKeep
import com.jaygindin.graincraft.app.sync.auth.Secret
import com.jaygindin.graincraft.app.sync.auth.SignIn
import com.jaygindin.graincraft.app.sync.auth.SignInResult
import com.jaygindin.graincraft.app.sync.auth.Tokens
import com.jaygindin.graincraft.app.testutil.InMemoryRemote
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout

class StoreStorageHostTest {
  private val root = Files.createTempDirectory("store-host")
  private val remote = InMemoryRemote(refusesStaleWrites = false)

  private val provider =
    object : CloudProvider {
      override val signIn = SignIn {
        val access = Secret("access")
        SignInResult.SignedIn(ME, refresh = null, Tokens(access, refresh = null, 0))
      }

      override fun connect(account: String, latest: Tokens?): RemoteFiles = remote
    }

  private fun host(provider: CloudProvider? = this.provider) =
    StoreStorageHost(FileWorkspaceStore(root) { 42L }, "Pixel", NothingToKeep, provider)

  private fun storage(host: StorageHost) =
    Storage(host, { 42L }, { "write-id" }, CoroutineScope(Dispatchers.Unconfined))

  @AfterTest
  fun delete() {
    root.toFile().deleteRecursively()
  }

  @Test
  fun aSystemThatKeepsTheSignInConnectsAndGoesOnAfterARestart() = runBlocking {
    val first = storage(host())
    first.connect()
    withTimeout(TIMEOUT) { first.syncing.progress.first { it.status is SyncStatus.UpToDate } }
    first.syncing.stop()

    val again = storage(host())
    again.start()
    withTimeout(TIMEOUT) { again.syncing.progress.first { it.status is SyncStatus.UpToDate } }
    assertEquals(ME, again.state.value.account)
    again.syncing.stop()
  }

  @Test
  fun oneCopyOfTheAppHasTheFolderAtATime() = runTest {
    val claim = assertNotNull(host().claim())
    assertNull(host().claim())
    claim.release()
    assertNotNull(host().claim()).release()
  }

  @Test
  fun keepsTheDevicesNameInTheStore() = runTest {
    host().save(StorageSettings(deviceName = "Shop phone"))
    assertEquals("Shop phone", host().load().deviceName)
  }

  private companion object {
    const val ME = "maker@example.com"
    const val TIMEOUT = 10_000L
  }
}
