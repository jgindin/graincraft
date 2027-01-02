package com.gindin.graincraft.app.data

import com.gindin.graincraft.app.sync.ShopChoice
import com.gindin.graincraft.app.sync.SyncDevice
import com.gindin.graincraft.app.sync.SyncEngine
import com.gindin.graincraft.app.sync.SyncPaths
import com.gindin.graincraft.app.sync.SyncStatus
import com.gindin.graincraft.app.testutil.InMemoryRemote
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.syncedBoard
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.started
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.stock.NewPiece
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.recordCuts
import java.nio.file.Files
import kotlin.io.path.exists
import kotlin.io.path.moveTo
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

/** Two devices that share one account, each with its own data folder. */
abstract class TwoDevicesBase : StoreTestBase() {
  private val remote = InMemoryRemote(refusesStaleWrites = false)
  private var ids = 0

  /** A device as it is between two starts of the app. */
  protected inner class Place(val name: String) {
    val folder = root.resolve(name)
    val file = folder.resolve("rack.json")
    val store
      get() = FileWorkspaceStore(folder) { now }

    val engine
      get() =
        SyncEngine(
          store.synced,
          remote,
          store.syncState("me"),
          SyncDevice({ name }, { now }) { "${ids++}".padStart(8, '0') },
        )

    suspend fun rack() = (store.loadRack() as RackLoad.Ready).rack

    suspend fun change(edit: Rack.() -> Rack) {
      now += 60_000
      rack().let { store.saveRack(it.edit(), basedOn = it) }
    }

    suspend fun sync() {
      now += 600_000
      engine.run {
        sync()
        assertIs<SyncStatus.UpToDate>(status.value)
      }
    }
  }

  protected val laptop = Place("Laptop")
  protected val phone = Place("Phone")

  protected suspend fun settle() =
    repeat(2) {
      laptop.sync()
      phone.sync()
    }

  protected fun older(rack: Rack) =
    RACK.encode(rack).replace("\"schemaVersion\": 3", "\"schemaVersion\": 2")

  /** Both take part, the laptop with a list that an older version wrote. */
  protected suspend fun join() {
    Files.createDirectories(laptop.folder)
    laptop.file.writeText(older(Rack(PlanLumber.w)))
    laptop.store.saveDesign(syncedBoard("x", "One"))
    laptop.store.saveDesign(syncedBoard("y", "Two"))
    laptop.engine.join(ShopChoice.THIS_DEVICE)
    phone.engine.join(ShopChoice.REMOTE)
    settle()
  }

  /** `WAL 9` is cut on the laptop from 24" to 6", or to nothing, and the phone starts a board. */
  protected suspend fun share(left: Int? = 6) {
    join()
    laptop.change {
      val size = left?.let { piece("wal9").size.copy(length = inch(it)) }
      cut("wal9", RecordedCuts(size), { "none" }, now)
    }
    settle()
    phone.change { started(PreviewExamples.a, "board", at = now) }
    settle()
    assertEquals("board", laptop.rack().claims()["wal14"]?.id)
  }

  protected fun Rack.piece(id: String) = pieces.single { it.id == id }

  /** As the changelog says to. */
  protected fun goBack() {
    laptop.file.moveTo(root.resolve("elsewhere.json"))
    laptop.folder.resolve("rack.schema-2.json").moveTo(laptop.file)
  }

  protected suspend fun assertNothingLost() {
    assertEquals(laptop.rack(), phone.rack())
    assertEquals(inch(6), laptop.rack().piece("wal9").size.length)
    assertFalse(laptop.rack().piece("wal9").checkLeftovers)
    assertEquals(listOf("board"), laptop.rack().builds.map { it.id })
  }
}

/**
 * An owner who shares the lumber between two devices goes back to the older version on one of them,
 * and later updates it again. Its list is then from before all that both did since.
 */
class OlderRackSyncTest : TwoDevicesBase() {
  @Test
  fun updatingAgainKeepsWhatWasDoneSince() =
    runBlocking<Unit> {
      share()
      val before = laptop.rack()
      goBack()
      settle()
      assertNothingLost()
      assertEquals(before, laptop.rack())
    }

  /** The list in the account is then not the one the laptop last agreed to. */
  @Test
  fun updatingAgainKeepsWhatTheOtherDeviceDidMeanwhile() =
    runBlocking<Unit> {
      share()
      goBack()
      phone.change { recordCuts("board", "wal14", RecordedCuts(null), { "cut" }, now) }
      phone.sync()
      settle()
      assertNothingLost()
      assertEquals(listOf("wal14"), laptop.rack().builds.single().cuts.map { it.pieceId })
      assertNotNull(laptop.rack().piece("wal14").removed)
    }

  @Test
  fun aPieceUsedUpSinceStaysUsedUp() =
    runBlocking<Unit> {
      share(left = null)
      goBack()
      settle()
      assertEquals(laptop.rack(), phone.rack())
      assertNotNull(phone.rack().piece("wal9").removed)
      assertEquals("board", phone.rack().claims()["wal14"]?.id)
    }

  private fun added(rack: Rack) =
    rack
      .add(NewPiece("hard-maple", PlanLumber.map2.size), 1, { "added" }, now)
      .edit("wal14", rack.piece("wal14").size, "bin 7", null, "")

  /** Saved last, but that is no reason to take the rest of its list for the newest. */
  @Test
  fun whatTheOlderVersionChangedIsKept() =
    runBlocking<Unit> {
      share()
      goBack()
      now += 60_000
      laptop.file.writeText(older(added(laptop.rack())))
      settle()
      assertNothingLost()
      assertNull(phone.rack().piece("added").removed)
      assertEquals("bin 7", phone.rack().piece("wal14").location)
      assertEquals("board", phone.rack().claims()["wal14"]?.id)
    }

  /** Saving writes the older list in the new format, so its version no longer tells. */
  @Test
  fun aChangeBeforeTheFirstSyncMakesNoDifference() =
    runBlocking<Unit> {
      share()
      goBack()
      laptop.change(::added)
      settle()
      assertNothingLost()
      assertNull(phone.rack().piece("added").removed)
    }

  /** Only the lumber list is from an older version, so the rest goes on from what was agreed. */
  @Test
  fun theDesignsAreStillAgreed() =
    runBlocking<Unit> {
      share()
      goBack()
      Files.delete(laptop.folder.resolve(SyncPaths.design("y")))
      assertEquals(
        setOf("x", "y"),
        laptop.store.syncState("me").load().agreed.keys.filter { it in setOf("x", "y") }.toSet(),
      )
      settle()
      assertFalse(phone.folder.resolve(SyncPaths.design("y")).exists())
      assertNothingLost()
    }

  /** One list changed on both, first as the older version left it and then in this one's format. */
  @Test
  fun changesToAListOfTheSameVersionAreStillBothKept() =
    runBlocking<Unit> {
      join()
      for (time in listOf("first", "second")) {
        laptop.change { edit("wal14", piece("wal14").size, time, null, "") }
        phone.change { edit("wal9", piece("wal9").size, time, null, "") }
        settle()
        assertEquals(laptop.rack(), phone.rack())
        assertEquals(listOf(time, time), phone.rack().pieces.map { it.location })
      }
    }
}
