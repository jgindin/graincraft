package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.design.WorkspaceJson
import com.gindin.graincraft.core.stock.BuildCut
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.claim
import com.gindin.graincraft.core.stock.duplicateLabels
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val RUNS = 400
private const val BEFORE = 8
private const val APART = 6
private const val CLOCK = 40L

/** What devices do to one rack while apart, combined in every order. */
class BuildCombineRandomTest : RandomDevicesBase() {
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

  private fun Rack.checkNothingLost(base: Rack, all: List<Rack>, why: String) {
    for ((id, records) in all.flatMap { it.builds }.groupBy { it.id }) {
      val before = base.builds.find { it.id == id }
      val stopped = before != null && all.any { r -> r.builds.none { it.id == id } }
      val kept = builds.find { it.id == id }
      val cuts: Map<String, List<BuildCut>> = records.flatMap { it.cuts }.groupBy { it.id }
      if (stopped) {
        val since = cuts.keys - before.cuts.map { it.id }.toSet()
        val built = records.any { it.builtAtMillis != before.builtAtMillis }
        assertEquals(since.isNotEmpty() || built, kept != null, "stopped: $why")
      }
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
    val before = Device("", Rack(lumber), 0)
    repeat(random.nextInt(BEFORE)) { before.step(random, random.nextLong(CLOCK)) }
    val devices = names.map { Device(it, before.rack, before.at) }
    devices.forEach { device ->
      repeat(random.nextInt(APART) + 1) { device.step(random, random.nextLong(CLOCK)) }
    }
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
