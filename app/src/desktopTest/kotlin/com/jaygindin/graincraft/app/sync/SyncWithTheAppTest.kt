package com.jaygindin.graincraft.app.sync

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.OWNER
import com.jaygindin.graincraft.app.testutil.signedInAs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class SyncWithTheAppTest {
  private val platform = FakePlatform()
  private val host = platform.storageHost

  private val app =
    object : LifecycleOwner {
      override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

  private fun connect() {
    platform.storage.connect()
    host.browser.complete(signedInAs(OWNER))
  }

  private fun open() {
    val sync = SyncWithTheApp(platform.storage.syncing, CoroutineScope(Dispatchers.Unconfined))
    app.lifecycle.addObserver(sync)
    app.lifecycle.currentState = Lifecycle.State.RESUMED
  }

  @Test
  fun comingBackToTheAppSyncs() {
    connect()
    open()
    app.lifecycle.currentState = Lifecycle.State.CREATED
    host.boardThere("b", "Made on the desktop")
    app.lifecycle.currentState = Lifecycle.State.RESUMED
    assertEquals(setOf("designs/b.graincraft.json"), host.files.files.keys)
  }

  @Test
  fun openingTheAppDoesNotSyncTwice() {
    connect()
    host.boardThere("b", "Made on the desktop")
    open()
    assertEquals(emptySet(), host.files.files.keys)
  }

  @Test
  fun leavingTheAppSendsWhatIsWaiting() {
    connect()
    open()
    host.boardHere("a", "Imported here")
    runBlocking { host.files.saved.emit(Unit) }
    assertEquals(emptyList(), host.namesThere())
    app.lifecycle.currentState = Lifecycle.State.CREATED
    assertEquals(listOf("a"), host.namesThere())
  }
}
