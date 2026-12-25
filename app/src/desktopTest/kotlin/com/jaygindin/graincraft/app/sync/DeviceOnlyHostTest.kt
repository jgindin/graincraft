package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.app.data.FileWorkspaceStore
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

class DeviceOnlyHostTest {
  private val root = Files.createTempDirectory("device-only")
  private val host = DeviceOnlyHost(FileWorkspaceStore(root) { 42L }, "Pixel")

  @AfterTest
  fun delete() {
    root.toFile().deleteRecursively()
  }

  @Test
  fun offersNoGoogleDriveAndNeverStartsASync() = runTest {
    val storage = Storage(host, { 42L }, { "id" }, CoroutineScope(Dispatchers.Unconfined))
    storage.start()
    storage.connect()
    val state = storage.state.value
    assertFalse(state.available)
    assertEquals("Pixel", state.deviceName)
    assertNull(state.connecting)
    assertNull(host.claim())
    assertFalse(Files.exists(root.resolve("sync")))
  }

  @Test
  fun keepsTheDevicesNameInTheStore() = runTest {
    host.save(StorageSettings(deviceName = "Shop phone"))
    assertEquals("Shop phone", host.load().deviceName)
  }
}
