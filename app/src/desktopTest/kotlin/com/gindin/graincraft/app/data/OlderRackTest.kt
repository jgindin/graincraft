package com.gindin.graincraft.app.data

import com.gindin.graincraft.app.sync.LocalFilesException
import com.gindin.graincraft.app.sync.ShopChoice
import com.gindin.graincraft.app.sync.SyncDevice
import com.gindin.graincraft.app.sync.SyncEngine
import com.gindin.graincraft.app.sync.SyncPaths
import com.gindin.graincraft.app.testutil.InMemoryRemote
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.core.stock.NewPiece
import com.gindin.graincraft.core.stock.Rack
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.moveTo
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** The rack file of an older version, kept as it was for an owner who goes back to that version. */
class OlderRackTest : StoreTestBase() {
  private val rackFile = root.resolve("rack.json")
  private val copy = root.resolve("rack.schema-2.json")

  private val board = NewPiece("hard-maple", surfaced(inch(1), inch(4), inch(20)))

  // The spacing isn't the app's own, so a copy that was read and written again would differ.
  private val old =
    """
    |{ "schemaVersion":2,
    |  "pieces": [{"id": "a", "label": {"code": "WAL", "numbers": [1]},
    |    "woodId": "black-walnut",
    |    "thickness": {"type": "surfaced", "thickness": 20637500},
    |    "width": 76200000, "length": 508000000, "location": "top rack", "addedAtMillis": 1}] }
    |"""
      .trimMargin()

  private suspend fun FileWorkspaceStore.rack() = (loadRack() as RackLoad.Ready).rack

  private suspend fun addBoard(id: String) =
    store.rack().let { rack ->
      store.saveRack(rack.add(board, 1, { id }, 10), basedOn = rack)
    }

  private fun engine(store: FileWorkspaceStore, name: String, remote: InMemoryRemote): SyncEngine {
    var ids = 0
    return SyncEngine(
      store.synced,
      remote,
      store.syncState("me"),
      SyncDevice({ name }, { now }) { "$name${ids++}" },
    )
  }

  @Test
  fun theFirstChangeKeepsTheOldFileAsItWas() =
    runBlocking<Unit> {
      rackFile.writeText(old)
      Files.setLastModifiedTime(rackFile, FileTime.fromMillis(5_000))
      store.rack()
      assertFalse(copy.exists(), "opening the app changes nothing")
      addBoard("b")
      assertContentEquals(old.encodeToByteArray(), copy.readBytes())
      assertEquals(5_000, copy.getLastModifiedTime().toMillis())
      assertTrue("\"schemaVersion\": 3" in rackFile.readText())
      assertEquals(listOf("a", "b"), store.rack().pieces.map { it.id })
    }

  @Test
  fun theNextChangeLeavesTheCopyAlone() =
    runBlocking<Unit> {
      rackFile.writeText(old)
      addBoard("b")
      addBoard("c")
      assertEquals(old, copy.readText())
      assertEquals(listOf("a", "b", "c"), store.rack().pieces.map { it.id })
    }

  // As after a crash between the copy and the write, or an owner who put the copy back.
  @Test
  fun aCopyThatIsThereIsNeverReplaced() =
    runBlocking<Unit> {
      rackFile.writeText(old)
      copy.writeText("the first copy")
      addBoard("b")
      assertEquals("the first copy", copy.readText())
      assertEquals(listOf("a", "b"), store.rack().pieces.map { it.id })
    }

  @Test
  fun withoutTheCopyTheRackIsNotWritten() =
    runBlocking<Unit> {
      rackFile.writeText(old)
      // A folder in the way of the copy's temp file fails the copy and nothing else.
      val inTheWay = root.resolve("rack.schema-2.json.tmp/full").createDirectories()
      assertFailsWith<IOException> { addBoard("b") }
      assertFailsWith<LocalFilesException> {
        store.synced.replace(SyncPaths.RACK, old, RACK.encode(Rack()), 9)
      }
      assertEquals(old, rackFile.readText())
      assertFalse(copy.exists())

      Files.delete(inTheWay)
      Files.delete(inTheWay.parent)
      addBoard("b")
      assertEquals(old, copy.readText())
      assertEquals(listOf("a", "b"), store.rack().pieces.map { it.id })
    }

  @Test
  fun joiningAnAccountKeepsTheOldFile() =
    runBlocking<Unit> {
      val remote = InMemoryRemote(refusesStaleWrites = false)
      val other = FileWorkspaceStore(root.resolve("other")) { now }
      other.saveRack(Rack().add(board, 1, { "theirs" }, 5))
      engine(other, "Phone", remote).run {
        join(ShopChoice.THIS_DEVICE)
        sync()
      }
      rackFile.writeText(old)
      engine(store, "Laptop", remote).run {
        join(ShopChoice.REMOTE)
        sync()
      }
      assertEquals(old, copy.readText())
      assertEquals(setOf("a", "theirs"), store.rack().pieces.map { it.id }.toSet())
    }

  @Test
  fun aSyncKeepsTheOldFileAndNeverSyncsTheCopy() =
    runBlocking<Unit> {
      val remote = InMemoryRemote(refusesStaleWrites = false)
      val other = FileWorkspaceStore(root.resolve("other")) { now }
      val phone = engine(other, "Phone", remote)
      val laptop = engine(store, "Laptop", remote)
      rackFile.writeText(old)
      laptop.join(ShopChoice.THIS_DEVICE)
      laptop.sync()
      assertEquals(old, rackFile.readText(), "a sync alone changes nothing")
      phone.join(ShopChoice.REMOTE)
      phone.sync()
      other.rack().let { other.saveRack(it.add(board, 1, { "theirs" }, 5), it) }
      phone.sync()
      laptop.sync()
      assertEquals(old, copy.readText())
      assertEquals(listOf("a", "theirs"), store.rack().pieces.map { it.id })
      assertEquals(
        setOf(SyncPaths.RACK),
        store.synced.snapshot().keys.filter { "rack" in it }.toSet(),
      )
      assertEquals(listOf(SyncPaths.RACK), remote.files.keys.filter { "rack" in it })
    }

  @Test
  fun theCopyPutBackOpensWithTheSamePieces() =
    runBlocking<Unit> {
      rackFile.writeText(old)
      val before = store.rack()
      addBoard("b")
      copy.moveTo(rackFile, overwrite = true)
      assertEquals(before, FileWorkspaceStore(root) { now }.rack())
      addBoard("c")
      assertEquals(old, copy.readText())
    }

  @Test
  fun aRackOfThisVersionIsNotCopied() =
    runBlocking<Unit> {
      addBoard("a")
      addBoard("b")
      assertFalse(Files.list(root).use { files -> files.anyMatch { "schema" in "$it" } })
    }
}
