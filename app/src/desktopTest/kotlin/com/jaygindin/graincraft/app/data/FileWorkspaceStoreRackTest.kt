package com.jaygindin.graincraft.app.data

import com.jaygindin.graincraft.core.stock.NewPiece
import com.jaygindin.graincraft.core.stock.PieceSize
import com.jaygindin.graincraft.core.stock.PieceThickness
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.RemovalReason
import com.jaygindin.graincraft.core.units.Length
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class FileWorkspaceStoreRackTest : StoreTestBase() {
  private val rackFile = root.resolve("rack.json")

  private var ids = 0

  private fun newId() = "id${++ids}"

  private val walnut =
    NewPiece(
      "black-walnut",
      PieceSize(
        PieceThickness.Surfaced(Length.inches(0, 13, 16)),
        Length.inches(3),
        Length.inches(20),
      ),
    )

  @Test
  fun noFileIsAnEmptyRack() = runBlocking {
    assertEquals(RackLoad.Ready(Rack()), store.loadRack())
    assertFalse(rackFile.exists())
  }

  @Test
  fun roundTrip() = runBlocking {
    val rack = Rack().add(walnut, 2, ::newId, nowMillis = 5)
    store.saveRack(rack)
    assertEquals(RackLoad.Ready(rack), store.loadRack())
    assertTrue(rackFile.readText().contains("\"schemaVersion\": 2"))
    assertEquals(listOf("rack.json"), root.listDirectoryEntries().map { it.fileName.toString() })
  }

  @Test
  fun newerRackIsLockedAndUntouched() = runBlocking {
    rackFile.writeText("""{"schemaVersion": 3, "pieces": []}""")
    val before = rackFile.readBytes()

    assertEquals(RackLoad.Newer, store.loadRack())
    assertFailsWith<IllegalStateException> { store.saveRack(Rack()) }
    assertFailsWith<IllegalStateException> { store.startNewRack() }

    assertContentEquals(before, rackFile.readBytes())
    assertEquals(listOf("rack.json"), root.listDirectoryEntries().map { it.fileName.toString() })
    assertTrue(store.notices.pending.value.isEmpty())
  }

  @Test
  fun unreadableRackStaysLockedAcrossLoads() = runBlocking {
    rackFile.writeText("not json")

    assertEquals(RackLoad.Unreadable("rack.json"), store.loadRack())
    assertEquals(RackLoad.Unreadable("rack.json"), FileWorkspaceStore(root) { now }.loadRack())
    assertFailsWith<IllegalStateException> { store.saveRack(Rack()) }
    assertEquals("not json", rackFile.readText())

    now = 42
    assertEquals("rack.unreadable-42.json", store.startNewRack())
    assertEquals("not json", root.resolve("rack.unreadable-42.json").readText())
    assertEquals(RackLoad.Ready(Rack()), store.loadRack())
    store.saveRack(Rack().add(walnut, 1, ::newId, 1))
    assertTrue(rackFile.exists())
  }

  @Test
  fun startNewRackNeedsAnUnreadableRack() =
    runBlocking<Unit> {
      assertFailsWith<IllegalStateException> { store.startNewRack() }
      store.saveRack(Rack())
      assertFailsWith<IllegalStateException> { store.startNewRack() }
    }

  @Test
  fun duplicateIdIsUnreadable() = runBlocking {
    val rack = Rack().add(walnut, 2, ::newId, 1)
    store.saveRack(rack)
    rackFile.writeText(rackFile.readText().replace("\"id2\"", "\"id1\""))
    assertEquals(RackLoad.Unreadable("rack.json"), store.loadRack())
  }

  @Test
  fun duplicateLabelIsReady() = runBlocking {
    val rack = Rack().add(walnut, 1, ::newId, 1)
    val twin = rack.pieces[0].copy(id = "twin")
    store.saveRack(rack.copy(pieces = rack.pieces + twin))
    val loaded = store.loadRack() as RackLoad.Ready
    assertEquals(2, loaded.rack.pieces.size)
  }

  @Test
  fun mistakenLabelStaysRetiredAfterReload() = runBlocking {
    var rack = Rack().add(walnut, 1, ::newId, 1)
    rack = rack.remove(rack.pieces[0].id, RemovalReason.MISTAKE, "", 2)
    store.saveRack(rack)

    val reloaded = (FileWorkspaceStore(root) { now }.loadRack() as RackLoad.Ready).rack
    assertEquals("WAL 2", reloaded.add(walnut, 1, ::newId, 3).pieces.last().label.toString())
  }

  @Test
  fun aSaveIsCombinedWithWhatASyncWroteMeanwhile() = runBlocking {
    val base = Rack().add(walnut, 1, ::newId, 1)
    store.saveRack(base)
    val synced = base.add(walnut, 1, { "theirs" }, 5)
    val text = store.synced.snapshot().getValue("rack.json").text
    store.saveRack(synced)
    val theirs = rackFile.readText()
    store.saveRack(base)
    assertTrue(store.synced.replace("rack.json", text, theirs, 5))

    val written = store.saveRack(base.add(walnut, 1, { "mine" }, 9), basedOn = base)
    assertEquals(
      mapOf("id1" to "WAL 1", "theirs" to "WAL 2", "mine" to "WAL 3"),
      written.pieces.associate { it.id to it.label.toString() },
    )
    assertEquals(RackLoad.Ready(written), store.loadRack())
  }

  @Test
  fun aNewRackIsAnnouncedSoThatASyncBringsThePiecesBack() =
    runBlocking<Unit> {
      rackFile.writeText("not json")
      val next =
        async(start = CoroutineStart.UNDISPATCHED) {
          withTimeoutOrNull(2_000) { store.synced.saved.first() }
        }
      store.startNewRack()
      assertEquals(Unit, next.await())
    }
}
