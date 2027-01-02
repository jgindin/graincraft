package com.gindin.graincraft.app.sync

import com.gindin.graincraft.app.testutil.TestDevice
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.started
import com.gindin.graincraft.app.ui.lumber.walnutEndGrain
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.design.WorkspaceJson
import com.gindin.graincraft.core.stock.NewPiece
import com.gindin.graincraft.core.stock.RACK_SCHEMA_VERSION
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.recordCuts
import com.gindin.graincraft.core.stock.stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** What [PreviewExamples.a] can have its walnut strips from. */
internal val SIZE = surfaced(inch(2), inch(4), inch(24))

internal var TestDevice.rack: Rack
  get() = files.files[SyncPaths.RACK]?.let { rackOf(SettingsKind.RACK.parse(it.text)) } ?: Rack()
  set(value) {
    val fields = WorkspaceJson.json.encodeToJsonElement(Rack.serializer(), value).jsonObject
    put(
      SyncPaths.RACK,
      JsonObject(mapOf("schemaVersion" to JsonPrimitive(RACK_SCHEMA_VERSION)) + fields).toString(),
    )
  }

internal fun Rack.with(id: String, at: Long, wood: String = "black-walnut") =
  add(NewPiece(wood, SIZE), 1, { id }, at)

private fun Rack.labels() = pieces.associate { it.id to it.label.toString() }

abstract class SyncRackBase : SyncSettingsBase() {
  protected suspend fun TestScope.joinWith(rack: Rack) {
    laptop.rack = rack
    laptop.join()
    phone.join()
    settle()
    laptop.recordEvents(backgroundScope)
    phone.recordEvents(backgroundScope)
  }
}

/** The lumber rack of devices that have joined. */
class SyncRackTest : SyncRackBase() {
  @Test
  fun aClashingLabelIsChangedAndToldOnce() = runTest {
    joinWith(Rack().with("old", 1))
    laptop.rack = laptop.rack.with("l1", 10)
    phone.rack = phone.rack.with("p1", 12)
    laptop.sync()
    phone.sync()
    settle()
    assertEquals(mapOf("old" to "WAL 1", "l1" to "WAL 2", "p1" to "WAL 3"), laptop.rack.labels())
    assertEquals(laptop.rack, phone.rack)
    assertEquals("WAL 2", laptop.rack.pieces.last().relabelFrom.toString())
    val told = assertIs<SyncEvent.Relabelled>((laptop.events + phone.events).single())
    assertEquals(listOf("p1"), told.pieces.map { it.id })
    laptop.rack = laptop.rack.relabelDone("p1")
    settle()
    assertEquals(null, phone.rack.pieces.last().relabelFrom)
  }

  @Test
  fun aRemovedBoardIsNotSaidToNeedALabel() = runTest {
    joinWith(Rack().with("old", 1))
    laptop.rack = laptop.rack.with("l1", 10)
    phone.rack = phone.rack.with("p1", 12).remove("p1", RemovalReason.USED, "", 13)
    settle()
    assertEquals("WAL 3", laptop.rack.labels()["p1"])
    assertEquals(emptyList(), laptop.events + phone.events)
  }

  @Test
  fun aPieceChangedOnBothIsNamedByItsLabel() = runTest {
    joinWith(Rack().with("old", 1))
    laptop.rack = laptop.rack.edit("old", SIZE, "bin 1", null, "")
    phone.rack = phone.rack.edit("old", SIZE, "bin 2", null, "")
    settle()
    val event = assertIs<SyncEvent.FieldsChosen>((laptop.events + phone.events).single())
    assertEquals(listOf(listOf("WAL 1", "location")), event.choices.map { it.path })
    assertEquals(laptop.rack, phone.rack)
  }

  @Test
  fun aRackStartedAgainGetsItsPiecesBack() = runTest {
    joinWith(Rack().with("old", 1))
    phone.files.files.remove(SyncPaths.RACK)
    settle()
    assertEquals(mapOf("old" to "WAL 1"), phone.rack.labels())
    phone.rack = Rack().with("new", 99)
    settle()
    assertEquals(mapOf("old" to "WAL 1", "new" to "WAL 2"), laptop.rack.labels())
  }

  @Test
  fun joiningSaysHowManyPiecesNeedLabels() = runTest {
    laptop.rack = Rack().with("l1", 1).with("l2", 4)
    laptop.join()
    val gone = Rack().with("p1", 2).with("p2", 5)
    phone.rack = gone.remove("p2", RemovalReason.USED, "", 6)
    assertEquals(RackPreview(here = 1, there = 2, relabelled = 1), phone.engine.previewJoin().rack)
    phone.put(SyncPaths.RACK, "{")
    assertEquals(RackPreview(here = 0, there = 2, relabelled = 0), phone.engine.previewJoin().rack)
  }
}

/** Boards in progress on devices that have joined, or are to. */
class SyncBoardsTest : SyncRackBase() {
  private val lumber = Rack(PlanLumber.w)

  private fun Rack.recorded(build: String, piece: String, at: Long) =
    recordCuts(build, piece, RecordedCuts(null), { "$build $piece" }, at)

  @Test
  fun cutsRecordedOnTwoDevicesAreKept() = runTest {
    joinWith(lumber.started(PreviewExamples.a, "1"))
    laptop.rack = laptop.rack.recorded("1", "wal9", 20)
    phone.rack = phone.rack.recorded("1", "wal14", 21)
    settle()
    assertEquals(laptop.rack, phone.rack)
    assertEquals(listOf("wal9", "wal14"), phone.rack.builds.single().cuts.map { it.pieceId })
    assertEquals(emptyList(), laptop.events + phone.events)
  }

  @Test
  fun onePieceStartedOnTwoDevicesGoesToOneBoard() = runTest {
    joinWith(lumber)
    laptop.rack = laptop.rack.started(walnutEndGrain, "2", at = 6)
    phone.rack = phone.rack.started(PreviewExamples.a, "1", at = 5)
    settle()
    assertEquals(laptop.rack, phone.rack)
    assertEquals(setOf("1"), laptop.rack.claims().values.map { it.id }.toSet())
    assertEquals(listOf("1", "2"), laptop.rack.builds.map { it.id })
  }

  @Test
  fun stoppingABoardReachesTheOtherDevice() = runTest {
    joinWith(lumber.started(PreviewExamples.a, "1"))
    laptop.rack = laptop.rack.stop("1")
    phone.rack = phone.rack.with("p", 30)
    settle()
    assertEquals(emptyList(), phone.rack.builds)
    assertEquals(laptop.rack, phone.rack)
  }

  @Test
  fun joiningKeepsTheBoardsOfBothDevices() = runTest {
    laptop.rack = lumber.started(PreviewExamples.a, "1").recorded("1", "wal9", 20)
    laptop.join()
    phone.rack = Rack().with("p1", 2).started(walnutEndGrain, "2")
    phone.engine.previewJoin()
    phone.join()
    settle()
    assertEquals(laptop.rack, phone.rack)
    assertEquals(setOf("1", "2"), phone.rack.builds.map { it.id }.toSet())
    assertEquals(1, phone.rack.builds.sumOf { it.cuts.size })
  }

  /** A device whose rack file was lost has not stopped the boards it no longer knows. */
  @Test
  fun aRackStartedAgainGetsItsBoardsBack() = runTest {
    joinWith(lumber.started(PreviewExamples.a, "1").recorded("1", "wal9", 20))
    phone.rack = Rack().with("new", 99)
    settle()
    assertEquals(listOf("1"), laptop.rack.builds.map { it.id })
    assertEquals(laptop.rack, phone.rack)
  }
}

/** Custom woods deleted on one device while another has boards of them. */
class SyncRackWoodsTest : SyncRackBase() {
  private fun woods(vararg names: String) =
    names.joinToString(",", """{"schemaVersion":1,"woods":[""", "]}") {
      """{"id":"$it","name":"$it"}"""
    }

  private val TestDevice.woodIds
    get() =
      SettingsKind.WOODS.idsIn(
        SettingsKind.WOODS.parse(files.files.getValue(SyncPaths.WOODS).text),
      )

  private val olive = Rack().withCustomCode("olive", "OLIV")

  @Test
  fun aDeletedWoodStaysWhileAPieceOfItIsInTheRack() = runTest {
    laptop.put(SyncPaths.WOODS, woods("olive", "elm"))
    joinWith(olive)
    laptop.put(SyncPaths.WOODS, woods("elm"))
    phone.rack = phone.rack.with("p", 5, "olive")
    phone.sync()
    settle()
    assertEquals(setOf("elm", "olive"), laptop.woodIds)
    assertEquals(setOf("elm", "olive"), phone.woodIds)
  }

  @Test
  fun aWoodDeletedBeforeThePieceWasSyncedComesBack() = runTest {
    laptop.put(SyncPaths.WOODS, woods("olive", "elm"))
    joinWith(olive)
    laptop.put(SyncPaths.WOODS, woods("elm"))
    laptop.sync()
    phone.rack = phone.rack.with("p", 5, "olive")
    settle()
    assertEquals(setOf("elm", "olive"), laptop.woodIds)
  }

  @Test
  fun aWoodOfRemovedPiecesCanGo() = runTest {
    laptop.put(SyncPaths.WOODS, woods("olive", "elm"))
    joinWith(olive.with("p", 5, "olive").remove("p", RemovalReason.USED, "", 6))
    laptop.put(SyncPaths.WOODS, woods("elm"))
    settle()
    assertEquals(setOf("elm"), phone.woodIds)
  }

  @Test
  fun noWoodGoesWhileTheRackCannotBeRead() = runTest {
    laptop.put(SyncPaths.WOODS, woods("olive", "elm"))
    joinWith(olive)
    phone.put(SyncPaths.RACK, "{")
    laptop.put(SyncPaths.WOODS, woods("elm"))
    settle()
    assertEquals(setOf("olive", "elm"), phone.woodIds)
    assertEquals("{", phone.files.files.getValue(SyncPaths.RACK).text)
  }

  @Test
  fun aWoodWaitsForARackThatChangesDuringTheSync() = runTest {
    laptop.put(SyncPaths.WOODS, woods("olive", "elm"))
    joinWith(olive)
    laptop.put(SyncPaths.WOODS, woods("elm"))
    laptop.sync()
    laptop.rack = laptop.rack.with("l", 4)
    laptop.sync()
    // While the phone takes the laptop's rack, the owner adds a board of the wood just deleted.
    phone.files.beforeReplace = { phone.rack = phone.rack.with("p", 5, "olive") }
    phone.sync()
    settle()
    assertEquals(setOf("elm", "olive"), laptop.woodIds)
  }
}
