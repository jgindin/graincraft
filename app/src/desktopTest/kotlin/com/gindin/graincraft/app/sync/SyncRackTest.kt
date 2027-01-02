package com.gindin.graincraft.app.sync

import com.gindin.graincraft.app.sync.drive.FakeDrive
import com.gindin.graincraft.app.testutil.InMemoryRemote
import com.gindin.graincraft.app.testutil.TestDevice
import com.gindin.graincraft.app.testutil.TestProvider
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.core.design.WorkspaceJson
import com.gindin.graincraft.core.stock.NewPiece
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.RACK_SCHEMA_VERSION
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.duplicateLabels
import com.gindin.graincraft.core.stock.inRack
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val ADD = 4
private val SIZE = surfaced(inch(1), inch(4), inch(20))

private var TestDevice.rack: Rack
  get() = files.files[SyncPaths.RACK]?.let { rackOf(SettingsKind.RACK.parse(it.text)) } ?: Rack()
  set(value) {
    val fields = WorkspaceJson.json.encodeToJsonElement(Rack.serializer(), value).jsonObject
    put(
      SyncPaths.RACK,
      JsonObject(mapOf("schemaVersion" to JsonPrimitive(RACK_SCHEMA_VERSION)) + fields).toString(),
    )
  }

private fun Rack.with(id: String, at: Long, wood: String = "black-walnut") =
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

/** Long random mixes of rack changes, failures and overlapping syncs on three devices. */
class SyncRackRandomTest {
  private var now = 0L
  private var ids = 0

  /** What is really pencilled on each board, by piece id. */
  private val pencilled = mutableMapOf<String, PieceLabel>()

  private fun act(device: TestDevice, random: Random) {
    val rack = device.rack
    val piece = rack.inRack().randomOrNull(random)
    // A device long out of touch can still ask for a label that the board has moved on from.
    val waiting =
      rack
        .inRack()
        .filter { it.relabelFrom != null && it.label >= pencilled.getValue(it.id) }
        .randomOrNull(random)
    val id = "${device.name}${ids++}"
    // Each change to a board needs one to change.
    device.rack =
      when (if (piece == null) ADD else random.nextInt(ADD + 2)) {
        0 -> waiting?.let { rack.relabelDone(it.id) } ?: rack
        1 -> rack.remove(piece!!.id, RemovalReason.USED, "", now)
        2 -> rack.edit(piece!!.id, SIZE, "bin $id", null, "")
        3 -> rack.cut(piece!!.id, RecordedCuts(SIZE, listOf(SIZE)), { id }, now)
        else -> rack.with(id, now)
      }
    mark(rack, device.rack)
  }

  private fun mark(earlier: Rack, now: Rack) {
    val before = earlier.pieces.associateBy { it.id }
    for (p in now.pieces) {
      val marked = before[p.id]?.let { it.relabelFrom != null && p.relabelFrom == null } ?: true
      if (marked) pencilled[p.id] = p.label
    }
  }

  private suspend fun mix(seed: Int, remote: TestProvider) {
    val random = Random(seed)
    val devices =
      listOf("Laptop", "Phone", "Tablet").map { TestDevice(it, remote.connect()) { now } }
    pencilled.clear()
    devices.forEach { it.join() }
    repeat(120) {
      now += random.nextLong(1, 60_000)
      val device = devices.random(random)
      act(device, random)
      if (random.nextInt(3) == 0) {
        if (random.nextInt(4) == 0) remote.failAt = random.nextInt(1, 8)
        val other = devices.filter { it != device }.random(random)
        if (random.nextInt(3) == 0) remote.inTheGap = { other.sync() }
        device.sync()
        remote.failAt = null
        remote.inTheGap = null
      }
    }
    repeat(4) {
      now += 600_000
      devices.forEach { it.sync() }
    }
    val label = "seed $seed, ${remote::class.simpleName}"
    assertEquals(1, devices.map { it.rack }.toSet().size, "devices differ: $label")
    val rack = devices[0].rack
    assertEquals(emptySet(), rack.duplicateLabels(), label)
    assertEquals(pencilled.keys, rack.pieces.map { it.id }.toSet(), label)
    for (p in rack.pieces) {
      assertEquals(pencilled[p.id], p.relabelFrom ?: p.label, "${p.id}: $label")
      val parent = rack.pieces.firstOrNull { it.id == p.parentId } ?: continue
      assertEquals(parent.label.numbers, p.label.numbers.dropLast(1), "${p.id}: $label")
    }
    assertTrue(rack.pieces.isNotEmpty())
    assertFalse(rack.pieces.any { it.relabelFrom == it.label })
  }

  @Test
  fun everyMixEndsWithTheSameRackAndNoPieceOrMarkLost() = runTest {
    for (seed in 1..40) for (mode in listOf(false, true)) mix(seed, InMemoryRemote(mode))
  }

  @Test
  fun everyMixThroughGoogleDriveDoesToo() = runTest {
    for (seed in 101..120) mix(seed, FakeDrive { now })
  }
}
