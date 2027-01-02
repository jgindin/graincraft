package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.design.WorkspaceJson
import com.gindin.graincraft.core.stock.BoardBuild
import com.gindin.graincraft.core.stock.BuildCut
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.NewPiece
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.claim
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.duplicateLabels
import com.gindin.graincraft.core.stock.held
import com.gindin.graincraft.core.stock.leftovers
import com.gindin.graincraft.core.stock.leftoversChecked
import com.gindin.graincraft.core.stock.markBuilt
import com.gindin.graincraft.core.stock.missing
import com.gindin.graincraft.core.stock.planAgain
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.recordCuts
import com.gindin.graincraft.core.stock.release
import com.gindin.graincraft.core.stock.releaseMisfits
import com.gindin.graincraft.core.stock.start
import com.gindin.graincraft.core.stock.stop
import com.gindin.graincraft.core.stock.stripsFor
import com.gindin.graincraft.core.stock.unclaimed
import com.gindin.graincraft.core.units.Length
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val RUNS = 400
private const val BEFORE = 8
private const val APART = 6
private const val CLOCK = 40L

/** What devices do to one rack while apart, combined in every order. */
class BuildCombineRandomTest : BuildCombineBase() {
  private val designs = listOf(first, second, first.copy(id = "third"))
  private val strips = stripsFor(first)

  /** One device: what it has, and when it was last changed there. */
  private class Device(val name: String, var rack: Rack, var at: Long)

  private fun Rack.attempt(change: Rack.() -> Rack): Rack =
    try {
      change()
    } catch (_: IllegalArgumentException) {
      this
    }

  private fun Random.size(): PieceSize =
    PlanExamples.surfaced(inch(1, 3, 4), inch(0, 1, 2) * nextInt(3, 16), inch(nextInt(15, 75)))

  /** The design as it was, or one of two changes to it, so that devices make the same one too. */
  private fun Random.design(): List<StripNeed> =
    when (nextInt(4)) {
      0 -> strips.map { it.copy(width = it.width - Length(1)) }
      1 -> strips.drop(1).map { if (it.id == 5) it.copy(length = it.length + inch(1)) else it }
      else -> strips
    }

  private fun Device.step(random: Random) {
    val now = random.nextLong(CLOCK)
    val next = rack.attempt {
      if (random.nextInt(3) == 0) changePiece(random, now) else changeBoard(random, now)
    }
    if (next != rack) at = now
    rack = next
  }

  private fun Rack.changePiece(random: Random, now: Long): Rack {
    val piece = pieces.random(random)
    return when (random.nextInt(6)) {
      0 -> add(NewPiece(piece.woodId, random.size()), 1, ::newId, now)
      1 -> edit(piece.id, random.size(), "", null, "").releaseMisfits(piece.id, profile)
      2 -> edit(piece.id, piece.size, "bin $now", null, "")
      3 ->
        if (piece.removed == null) release(piece.id).remove(piece.id, RemovalReason.USED, "", now)
        else restore(piece.id)
      4 -> leftoversChecked(piece.id)
      else -> cut(piece.id, RecordedCuts(piece.size, listOf(piece.size)), ::newId, now)
    }
  }

  private fun Rack.release(pieceId: String) =
    claims()[pieceId]?.let { release(it.id, pieceId, LostReason.REMOVED) } ?: this

  private fun Rack.changeBoard(random: Random, now: Long): Rack {
    val build = builds.filter { it.inProgress }.randomOrNull(random)
    val id = build?.id ?: return start(random, now)
    return when (random.nextInt(9)) {
      0 -> start(random, now)
      1 -> planAgain(id, random.design(), profile, now)
      2 -> release(id, build.pieces.keys.randomOrNull(random) ?: "", LostReason.RELEASED)
      3 -> if (random.nextInt(2) == 0) stop(id) else this
      4 -> markBuilt(id, now)
      5 -> claim(id, planLumber(build.missing(), unclaimed(), profile), now)
      else -> record(random, now)
    }
  }

  private fun Rack.start(random: Random, now: Long) =
    start(newId(), designs.random(random), planLumber(strips, unclaimed(), profile), now)

  private fun Rack.record(random: Random, now: Long): Rack {
    val (pieceId, build) = claims().entries.randomOrNull(random) ?: return this
    val left = leftovers(piece(pieceId).size, build.pieces.getValue(pieceId).sections, profile)
    val spoiled = build.stripsIn(pieceId).filter { random.nextInt(4) == 0 }.toSet()
    return recordCuts(
      build.id,
      pieceId,
      RecordedCuts(left.end, left.edges.filterNotNull(), spoiled),
      ::newId,
      now,
    )
  }

  private fun combine(base: Rack, a: Device, b: Device, why: String): Device {
    val result = combineRacks(base, RackSide(a.rack, a.at), RackSide(b.rack, b.at))
    val other = combineRacks(base, RackSide(b.rack, b.at), RackSide(a.rack, a.at))
    assertEquals(result, other, "the sides matter: $why")
    val rack = result.rack
    for (agreed in listOf(base, rack, null)) {
      val again = combineRacks(agreed, RackSide(rack, 1), RackSide(rack, 2))
      assertEquals(CombinedRack(rack, emptyList(), emptyList()), again, "not settled: $why")
    }
    return Device(a.name + b.name, rack, maxOf(a.at, b.at))
  }

  /** What must hold of [all] combined, in whatever order. */
  private fun Rack.check(base: Rack, all: List<Rack>, why: String) {
    checkClaims(why)
    for (build in builds) build.checkStrips(why)
    checkNothingLost(base, all, why)
    assertEquals(all.flatMap { r -> r.pieces.map { it.id } }.toSet(), pieces.map { it.id }.toSet())
    assertEquals(emptySet(), duplicateLabels(), why)
    for (piece in base.pieces) {
      val times = all.map { it.piece(piece.id).cutAtMillis }.filter { it != piece.cutAtMillis }
      if (times.distinct().size > 1) assertTrue(piece(piece.id).checkLeftovers, "not flagged: $why")
    }
    val text = WorkspaceJson.json.encodeToString(Rack.serializer(), this)
    assertEquals(this, WorkspaceJson.json.decodeFromString(Rack.serializer(), text), why)
  }

  private fun Rack.checkClaims(why: String) {
    val live = builds.flatMap { b ->
      b.pieces.filterValues { it.isClaim }.map { (id, c) -> Triple(b, id, c) }
    }
    assertEquals(live.size, live.map { it.second }.toSet().size, "a piece is held twice: $why")
    for ((build, pieceId, claim) in live) {
      assertTrue(build.inProgress, "a built board holds a piece: $why")
      assertEquals(null, piece(pieceId).removed, "a removed piece is held: $why")
      assertEquals(piece(pieceId).cutAtMillis, claim.pieceCutAtMillis, "cut since: $why")
    }
    for ((_, same) in builds.filter { it.inProgress }.groupBy { it.designId }) {
      assertTrue(same.size == 1 || same.all { it.cuts.isNotEmpty() }, "started twice: $why")
    }
  }

  private fun BoardBuild.checkStrips(why: String) {
    val claimed = pieces.values.filter { it.isClaim }.flatMap { it.sections }.flatMap { it.strips }
    val cut = cuts.flatMap { held(it) }
    val all = claimed.map { it.stripId } + cut + missing().map { it.id }
    assertEquals(strips.map { it.id }.sorted(), all.sorted(), "a strip is lost or twice: $why")
    for (one in cuts) assertTrue(held(one).none { it in one.spoiled }, why)
  }

  private fun Rack.checkNothingLost(base: Rack, all: List<Rack>, why: String) {
    for ((id, records) in all.flatMap { it.builds }.groupBy { it.id }) {
      val stopped =
        base.builds.any { it.id == id } && all.any { r -> r.builds.none { it.id == id } }
      val kept = builds.find { it.id == id }
      val cuts: Map<String, List<BuildCut>> = records.flatMap { it.cuts }.groupBy { it.id }
      if (kept == null) assertTrue(stopped || cuts.isEmpty(), "a board with cuts is gone: $why")
      else
        for ((cutId, same) in cuts) {
          val cut = kept.cuts.single { it.id == cutId }
          val spoiled = same.flatMap { it.spoiled }.toSet()
          assertEquals(same.first().copy(spoiled = spoiled), cut, "a cut changed: $why")
        }
    }
  }

  private fun apart(seed: Int, names: List<String>): Pair<Rack, List<Device>> {
    val random = Random(seed)
    val lumber = rackW.pieces + PlanExamples.map3 + wal7
    val before = Device("", Rack(lumber), 0)
    repeat(random.nextInt(BEFORE)) { before.step(random) }
    val devices = names.map { Device(it, before.rack, before.at) }
    devices.forEach { device -> repeat(random.nextInt(APART) + 1) { device.step(random) } }
    return before.rack to devices
  }

  @Test
  fun twoDevicesEndTheSame() {
    for (seed in 0 until RUNS) {
      val (base, devices) = apart(seed, listOf("a", "b"))
      val (a, b) = devices
      combine(base, a, b, "seed $seed").rack.check(base, listOf(a.rack, b.rack), "seed $seed")
    }
  }

  /** What the board has and where the rest is to come from. Why a claim was lost is left out. */
  private fun Rack.standing() = builds.map { b ->
    b.copy(pieces = b.pieces.filterValues { it.isClaim })
  }

  /**
   * Whether two devices' boards were in each other's way, so that combining them took a side: for
   * one of two plans, for one of two boards of a design, or for one of two claims.
   */
  private fun Rack.tookASide(base: Rack, one: Rack, two: Rack): Boolean {
    val lost = (one.builds + two.builds).flatMap { it.pieces.values }.filter { !it.isClaim }.toSet()
    val settled = setOf(LostReason.CLAIMED_ELSEWHERE, LostReason.RELEASED)
    return (one.builds + two.builds).any { was ->
      val now = builds.find { it.id == was.id }
      val before = base.builds.find { it.id == was.id }
      if (now == null) was != before
      else {
        val otherPlan = now.strips != was.strips && was.strips != before?.strips
        otherPlan ||
          was.pieces.any { (id, claim) ->
            val left =
              now.pieces[id]?.takeIf {
                claim.isClaim && it.claimedAtMillis == claim.claimedAtMillis
              }
            left != null && left != claim && left !in lost && (left.isClaim || left.lost in settled)
          }
      }
    }
  }

  /**
   * The cuts, and what is known of each piece, never depend on the order. Which board holds a piece
   * can, but only once two of the devices' boards wanted the same: see [ThreeDevicesTest].
   */
  @Test
  fun threeDevicesEndTheSame() {
    var conflicts = 0
    var different = 0
    for (seed in 0 until RUNS) {
      val (base, devices) = apart(seed, listOf("a", "b", "c"))
      val all = devices.map { it.rack }
      var tookASide = false
      val ends = devices.map { last ->
        val (one, two) = devices - last
        val why = "seed $seed, ${last.name} last"
        val half = combine(base, one, two, why)
        tookASide = tookASide || half.rack.tookASide(base, one.rack, two.rack)
        combine(base, half, last, why).rack.also { it.check(base, all, why) }
      }
      fun <T> same(what: String, of: (Rack) -> T) =
        assertEquals(1, ends.map(of).toSet().size, "$what: seed $seed")
      same("cuts") { rack -> rack.builds.flatMap { it.cuts }.toSet() }
      same("pieces") { rack ->
        rack.pieces.map { Triple(it.id, it.cutAtMillis, it.checkLeftovers) }
      }
      if (!tookASide) same("boards") { it.standing() }
      if (tookASide) conflicts++
      if (ends.map { it.standing() }.toSet().size > 1) different++
    }
    assertTrue(conflicts in RUNS / 4..RUNS * 3 / 4, "$conflicts of $RUNS had boards in the way")
    assertTrue(different <= conflicts / 10, "$different of $conflicts ended differently")
  }
}
