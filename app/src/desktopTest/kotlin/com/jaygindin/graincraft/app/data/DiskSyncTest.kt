package com.jaygindin.graincraft.app.data

import com.jaygindin.graincraft.app.sync.Agreed
import com.jaygindin.graincraft.app.sync.FileHealth
import com.jaygindin.graincraft.app.sync.FileText
import com.jaygindin.graincraft.app.sync.LocalFilesException
import com.jaygindin.graincraft.app.sync.ShopChoice
import com.jaygindin.graincraft.app.sync.SyncDevice
import com.jaygindin.graincraft.app.sync.SyncEngine
import com.jaygindin.graincraft.app.sync.SyncPaths
import com.jaygindin.graincraft.app.sync.SyncState
import com.jaygindin.graincraft.app.testutil.InMemoryRemote
import com.jaygindin.graincraft.app.testutil.TestDevice
import com.jaygindin.graincraft.app.testutil.inch
import com.jaygindin.graincraft.app.testutil.surfaced
import com.jaygindin.graincraft.app.testutil.syncedBoard
import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import com.jaygindin.graincraft.core.design.DesignJson
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.stock.NewPiece
import com.jaygindin.graincraft.core.stock.Rack
import java.nio.file.Files
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** The data folder as the sync engine reads and writes it. */
class DiskSyncTest : StoreTestBase() {
  private val synced
    get() = store.synced

  private val board = SyncPaths.design("a")
  private val shop = root.resolve(SyncPaths.SHOP)

  @Test
  fun theSnapshotHasEverySyncedFileAndNothingElse() =
    runBlocking<Unit> {
      store.saveDesign(syncedBoard("a", "One"))
      store.saveDesign(syncedBoard("b", "Two"))
      store.trashDesign("b")
      store.saveShopProfile(ShopProfile())
      store.saveCustomWoods(emptyList())
      store.saveSettings(AppSettings())
      store.saveRack(Rack())
      root.resolve("designs/notes.txt").writeText("mine")
      assertEquals(
        setOf(
          board,
          SyncPaths.trashed("b"),
          SyncPaths.SHOP,
          SyncPaths.WOODS,
          SyncPaths.SETTINGS,
          SyncPaths.RACK,
        ),
        synced.snapshot().keys,
      )
      assertEquals(root.resolve(board).readText(), synced.snapshot().getValue(board).text)
    }

  @Test
  fun replaceChecksTheFileAndSetsItsTime() =
    runBlocking<Unit> {
      assertTrue(synced.replace(board, null, "one", 5_000))
      assertEquals(5_000, root.resolve(board).getLastModifiedTime().toMillis())
      assertFalse(synced.replace(board, null, "two", 6_000))
      assertFalse(synced.replace(board, "other", null, 6_000))
      assertEquals("one", root.resolve(board).readText())
      assertTrue(synced.replace(board, "one", null, 6_000))
      assertFalse(root.resolve(board).exists())
    }

  @Test
  fun aPathOutsideTheSyncedFilesIsRefused() =
    runBlocking<Unit> {
      for (path in
        listOf("device.json", "designs/../x.graincraft.json", "../settings.json")) assertFailsWith<
        IllegalArgumentException,
      > {
        synced.replace(path, null, "x", 0)
      }
    }

  @Test
  fun aFileThatCannotBeReadIsDamagedNotMissing() =
    runBlocking<Unit> {
      root.resolve(board).createDirectories()
      val file = synced.snapshot().getValue(board)
      assertEquals(FileHealth.DAMAGED, synced.health(board, file.text))
    }

  @Test
  fun healthTellsNewerFromDamaged() {
    val mine = DesignJson.encode(syncedBoard("a", "One"))
    assertEquals(FileHealth.GOOD, synced.health(board, mine))
    assertEquals(FileHealth.DAMAGED, synced.health(SyncPaths.design("b"), mine))
    assertEquals(FileHealth.NEWER, synced.health(board, """{"schemaVersion": 99}"""))
    assertEquals(FileHealth.GOOD, synced.health(SyncPaths.WOODS, "[]"))
    assertEquals(FileHealth.NEWER, synced.health(SyncPaths.SHOP, """{"schemaVersion": 99}"""))
    assertEquals(FileHealth.DAMAGED, synced.health(SyncPaths.SHOP, "{"))
    assertEquals(FileHealth.NEWER, synced.health(SyncPaths.RACK, """{"schemaVersion": 3}"""))
  }

  @Test
  fun anOlderSettingsFileIsSplitBeforeItIsSynced() =
    runBlocking<Unit> {
      root.createDirectories()
      root.resolve("settings.json").writeText("""{"units": "MILLIMETRE", "theme": "DARK"}""")
      val text = synced.snapshot().getValue(SyncPaths.SETTINGS).text
      synced.replace(SyncPaths.SETTINGS, text, """{"units": "INCH"}""", 0)
      assertEquals(ThemeChoice.DARK, store.loadSettings().theme)
    }

  @Test
  fun savingWhatIsAlreadyThereKeepsItsTime() =
    runBlocking<Unit> {
      store.saveShopProfile(ShopProfile())
      synced.replace(SyncPaths.SHOP, shop.readText(), shop.readText(), 5_000)
      store.saveShopProfile(ShopProfile())
      assertEquals(5_000, shop.getLastModifiedTime().toMillis())
      store.saveShopProfile(ShopProfile(glue = "Hide glue"))
      assertTrue(shop.getLastModifiedTime().toMillis() > 5_000)
    }

  @Test
  fun aSetAsideProfileIsMarkedUntilTheSyncReplacesIt() =
    runBlocking<Unit> {
      root.createDirectories()
      shop.writeText("{")
      store.loadShopProfile()
      store.saveShopProfile(ShopProfile())
      assertFalse(synced.snapshot().getValue(SyncPaths.SHOP).setAside, "nothing is synced yet")
      store.syncState("me").save(SyncState(joined = true))
      shop.writeText("{")
      store.loadShopProfile()
      store.saveShopProfile(ShopProfile())
      assertTrue(synced.snapshot().getValue(SyncPaths.SHOP).setAside)
      synced.replace(SyncPaths.SHOP, shop.readText(), "{}", 0)
      assertFalse(synced.snapshot().getValue(SyncPaths.SHOP).setAside)
    }

  @Test
  fun onlyTheAppsOwnChangesAreAnnounced() =
    runBlocking<Unit> {
      suspend fun announced(change: suspend () -> Unit): Boolean {
        val next =
          async(start = CoroutineStart.UNDISPATCHED) {
            withTimeoutOrNull(200) { synced.saved.first() }
          }
        change()
        return next.await() != null
      }
      assertTrue(announced { store.saveDesign(syncedBoard("a", "One")) })
      assertFalse(announced { store.saveDesign(syncedBoard("a", "One")) })
      assertTrue(announced { store.saveRack(Rack()) })
      assertTrue(announced { store.trashDesign("a") })
      assertTrue(announced { store.restoreDesign("a") })
      assertFalse(announced { synced.replace(SyncPaths.SHOP, null, "{}", 0) })
    }
}

/** What the engine remembers on disk, and the engine at work on real files. */
class DiskSyncEngineTest : StoreTestBase() {
  private val synced
    get() = store.synced

  private val board = SyncPaths.design("a")

  @Test
  fun theStateIsKeptPerAccountWithoutNamingIt() =
    runBlocking<Unit> {
      val state =
        SyncState(
          joined = true,
          agreed = mapOf("a" to Agreed(FileText(board, "x"), "1", listOf("w"))),
        )
      store.syncState("me@example.com").save(state)
      assertEquals(state, store.syncState("me@example.com").load())
      assertEquals(SyncState(), store.syncState("you@example.com").load())
      val file = root.resolve("sync").listDirectoryEntries().single()
      assertFalse("example" in file.name)
      file.writeText("{")
      assertEquals(SyncState(), store.syncState("me@example.com").load())
    }

  @Test
  fun aFailingDiskIsReportedAsSuch() =
    runBlocking<Unit> {
      Files.createDirectories(root)
      root.resolve("designs").writeText("a file where the folder should be")
      assertFailsWith<LocalFilesException> { synced.replace(board, null, "x", 0) }
    }

  @Test
  fun theStoreAndAnotherDeviceEndUpTheSame() =
    runBlocking<Unit> {
      var now = 1_000_000L
      val remote = InMemoryRemote(refusesStaleWrites = false)
      val phone = TestDevice("Phone", remote) { now }
      var ids = 0
      val device = SyncDevice({ "Laptop" }, { now }) { "laptop${ids++}" }
      val engine = SyncEngine(synced, remote, store.syncState("me"), device)
      store.saveDesign(syncedBoard("a", "One"))
      store.saveShopProfile(ShopProfile(glue = "Hide glue"))
      engine.join(ShopChoice.THIS_DEVICE)
      engine.sync()
      phone.join()
      phone.save("a", "Two")
      phone.save("b", "New")
      phone.sync()
      now += 600_000
      store.trashDesign("a")
      engine.sync()
      val names = store.listDesigns().map { (it as StoredDesign.Readable).design.name }
      assertEquals(listOf("New", "Two"), names.sorted())
      assertTrue("Hide glue" in phone.files.files.getValue(SyncPaths.SHOP).text)
    }

  @Test
  fun twoDataFoldersEndUpWithOneRack() =
    runBlocking<Unit> {
      var now = 1_000_000L
      val remote = InMemoryRemote(refusesStaleWrites = false)
      val other = FileWorkspaceStore(root.resolve("other")) { now }
      val engines =
        listOf(store to "Laptop", other to "Phone").map { (store, name) ->
          var ids = 0
          val device = SyncDevice({ name }, { now }) { "$name${ids++}" }
          SyncEngine(store.synced, remote, store.syncState("me"), device)
        }
      suspend fun syncAll() =
        repeat(2) {
          now += 600_000
          engines.forEach { it.sync() }
        }
      suspend fun FileWorkspaceStore.rack() = (loadRack() as RackLoad.Ready).rack
      suspend fun FileWorkspaceStore.addBoard(id: String, at: Long) =
        saveRack(
          rack().add(NewPiece("black-walnut", surfaced(inch(1), inch(4), inch(20))), 1, { id }, at),
        )

      store.addBoard("old", 1)
      engines.forEach { it.join(ShopChoice.REMOTE) }
      syncAll()
      store.addBoard("laptop", 10)
      other.addBoard("phone", 12)
      syncAll()
      assertEquals(store.rack(), other.rack())
      val labels = other.rack().pieces.associate { it.id to "${it.label} ${it.relabelFrom}" }
      assertEquals(
        mapOf("old" to "WAL 1 null", "laptop" to "WAL 2 null", "phone" to "WAL 3 WAL 2"),
        labels,
      )
      store.saveRack(store.rack().relabelDone("phone"))
      syncAll()
      assertEquals(null, other.rack().pieces.last().relabelFrom)
      assertTrue("\"schemaVersion\": 2" in root.resolve("other/rack.json").readText())
    }
}
