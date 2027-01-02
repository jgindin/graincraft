package com.gindin.graincraft.app.sync

import com.gindin.graincraft.app.sync.drive.FakeDrive
import com.gindin.graincraft.app.testutil.InMemoryRemote
import com.gindin.graincraft.app.testutil.TestDevice
import com.gindin.graincraft.app.testutil.TestProvider
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.claim
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.duplicateLabels
import com.gindin.graincraft.core.stock.held
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.stock.leftoversChecked
import com.gindin.graincraft.core.stock.loseClaims
import com.gindin.graincraft.core.stock.markBuilt
import com.gindin.graincraft.core.stock.missing
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.recordCuts
import com.gindin.graincraft.core.stock.start
import com.gindin.graincraft.core.stock.stop
import com.gindin.graincraft.core.stock.stripsOf
import com.gindin.graincraft.core.stock.unclaimed
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val ADD = 4
private const val BOARDS = 6
private const val CHECK = ADD + BOARDS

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
    // Each change to a piece needs one to change. A board's pieces are changed as the app does.
    device.rack =
      when (if (piece == null) ADD else random.nextInt(CHECK + 1)) {
        0 -> waiting?.let { rack.relabelDone(it.id) } ?: rack
        1 ->
          rack
            .loseClaims(piece!!.id, LostReason.REMOVED)
            .remove(piece.id, RemovalReason.USED, "", now)
        2 -> rack.edit(piece!!.id, SIZE, "bin $id", null, "")
        3 -> rack.cutSome(piece!!.id, random, id)
        in ADD + 1 until CHECK -> rack.changeBoard(random, id)
        CHECK -> rack.checkOne(random)
        else -> rack.with(id, now)
      }
    mark(rack, device.rack)
    val times = rack.pieces.associate { it.id to it.cutAtMillis }
    for (cut in device.rack.pieces.filter { it.id in times && it.cutAtMillis != times[it.id] }) {
      knownAt[id] = rack.cutsOf(cut.id)
    }
  }

  /** Each cut leaves one piece, whose id names it, and that piece never leaves the file. */
  private fun Rack.cutsOf(pieceId: String) =
    pieces.filter { it.parentId == pieceId }.map { it.id }.toSet()

  /** The cuts of the same piece that a device knew of when it made another. */
  private val knownAt = mutableMapOf<String, Set<String>>()

  /** The cuts of one piece that were there when the owner pressed Checked. */
  private val checked = mutableListOf<Set<String>>()

  private fun Rack.checkOne(random: Random): Rack {
    val piece = pieces.filter { it.checkLeftovers }.randomOrNull(random)
    if (piece == null || random.nextInt(3) > 0) return this
    checked += cutsOf(piece.id)
    return leftoversChecked(piece.id)
  }

  /** The pieces cut twice with neither device knowing, and not checked since. */
  private fun Rack.unchecked(): List<StockPiece> = pieces.filter { piece ->
    val cuts = cutsOf(piece.id)
    cuts.any { one ->
      cuts.any { two ->
        one < two &&
          one !in knownAt.getValue(two) &&
          two !in knownAt.getValue(one) &&
          checked.none { one in it && two in it }
      }
    }
  }

  private val designs = listOf("one", "two", "three").map { PreviewExamples.a.copy(id = it) }
  private val strips = stripsOf(PreviewExamples.compile(PreviewExamples.a).cutList)

  /** The cuts recorded on any device, each with the board it is for. */
  private val recorded = mutableMapOf<String, String>()
  private val stopped = mutableSetOf<String>()

  /** How many pieces all the mixes left to be checked. */
  private var toCheck = 0

  private fun Rack.cutSome(pieceId: String, random: Random, id: String): Rack {
    val board = claims()[pieceId]
    if (board == null) return cut(pieceId, RecordedCuts(SIZE, listOf(SIZE)), { id }, now)
    recorded["$id cut"] = board.id
    val strips = board.pieces.getValue(pieceId).sections.flatMap { it.strips }.map { it.stripId }
    val spoiled = strips.filter { random.nextInt(4) == 0 }.toSet()
    // The first id is the leftover's, and the next the cut's.
    val ids = ArrayDeque(listOf(id, "$id cut"))
    val cuts = RecordedCuts(SIZE, listOf(SIZE), spoiled)
    return recordCuts(board.id, pieceId, cuts, ids::removeFirst, now)
  }

  private fun Rack.changeBoard(random: Random, id: String): Rack {
    val design = designs.random(random)
    val build = builds.find { it.designId == design.id && it.inProgress }
    return when {
      build == null -> start(id, design, planLumber(strips, unclaimed(), ShopProfile()), now)
      random.nextInt(8) == 0 -> stop(build.id).also { stopped += build.id }
      random.nextInt(8) == 0 && build.pieces.values.none { it.isClaim } -> markBuilt(build.id, now)
      else -> claim(build.id, planLumber(build.missing(), unclaimed(), ShopProfile()), now)
    }
  }

  /** What must be true of the boards once all is combined. */
  private fun checkBoards(rack: Rack, label: String) {
    val cuts = rack.builds.flatMap { build -> build.cuts.map { it.id to build.id } }.toMap()
    // A board changed on one device after it was stopped on another comes back, without the cuts
    // that only the device that stopped it knew.
    assertEquals(
      recorded.filterValues { it !in stopped },
      cuts.filterValues { it !in stopped },
      label,
    )
    assertTrue(recorded.entries.containsAll(cuts.entries), label)
    val held = rack.builds.flatMap { b -> b.pieces.filterValues { it.isClaim }.keys }
    assertEquals(held.size, held.toSet().size, "a piece is held twice: $label")
    for (build in rack.builds) {
      val claimed = build.pieces.values.filter { it.isClaim }.flatMap { it.sections }
      val all =
        claimed.flatMap { s -> s.strips.map { it.stripId } } +
          build.cuts.flatMap { build.held(it) } +
          build.missing().map { it.id }
      assertEquals(build.strips.map { it.id }.sorted(), all.sorted(), "a strip is lost: $label")
    }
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
    recorded.clear()
    stopped.clear()
    knownAt.clear()
    checked.clear()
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
    checkBoards(rack, label)
    for (piece in rack.unchecked()) assertTrue(
      piece.checkLeftovers,
      "${piece.id} not flagged: $label",
    )
    toCheck += rack.unchecked().size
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
    assertTrue(toCheck > 20, "only $toCheck pieces were left to check")
  }

  @Test
  fun everyMixThroughGoogleDriveDoesToo() = runTest {
    for (seed in 101..120) mix(seed, FakeDrive { now })
  }
}
