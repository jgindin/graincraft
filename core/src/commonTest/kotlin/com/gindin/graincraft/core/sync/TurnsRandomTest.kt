package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.duplicateLabels
import com.gindin.graincraft.core.stock.leftoversChecked
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val RUNS = 150
private const val STEPS = 60

/**
 * Devices that sync in turns with one shared copy and go on working, each from what it last synced.
 * That is how a device comes to know of its own cut as agreed, and not of the other's.
 */
class TurnsRandomTest : RandomDevicesBase() {
  /**
   * What is known where one rack is: the times of each piece's cuts, the pairs of them made without
   * knowing of each other, and the pairs whose leftovers the owner has checked.
   */
  private data class Known(
    val cuts: Map<String, Set<Long>> = emptyMap(),
    val apart: Set<Triple<String, Long, Long>> = emptySet(),
    val checked: Set<Triple<String, Long, Long>> = emptySet(),
  ) {
    operator fun plus(other: Known): Known {
      val all = (cuts.keys + other.cuts.keys).associateWith { of(it) + other.of(it) }
      val met =
        all.keys.flatMap { id ->
          (of(id) - other.of(id)).flatMap { one ->
            (other.of(id) - of(id)).map { two -> Triple(id, minOf(one, two), maxOf(one, two)) }
          }
        }
      return Known(all, apart + other.apart + met, checked + other.checked)
    }

    fun of(id: String): Set<Long> = cuts[id].orEmpty()

    /** This, after a device changed [was] into [now]. */
    fun after(was: StockPiece, now: StockPiece): Known {
      val time = now.cutAtMillis.takeIf { it != was.cutAtMillis }
      val pressed = was.checkLeftovers && !now.checkLeftovers
      return copy(
        cuts = if (time == null) cuts else cuts + (was.id to of(was.id) + time),
        checked = if (pressed) checked + apart.filter { it.first == was.id } else checked,
      )
    }

    val unchecked: Set<String>
      get() = (apart - checked).map { it.first }.toSet()
  }

  /** A device, or the shared copy, with what it last synced. */
  private inner class Place(name: String, rack: Rack) {
    val device = Device(name, rack, 0)
    var base: Rack? = rack
    var known = Known()
  }

  private fun Rack.check(known: Known, why: String) {
    checkClaims(why)
    assertEquals(emptySet(), duplicateLabels(), why)
    for (id in known.unchecked) assertTrue(piece(id).checkLeftovers, "$id not flagged: $why")
  }

  /** @param answered false when the upload arrives and [place] never hears that it did. */
  private fun sync(place: Place, remote: Place, why: String, answered: Boolean = true) {
    val (mine, theirs) = place.device to remote.device
    val a = RackSide(mine.rack, mine.at)
    val b = RackSide(theirs.rack, theirs.at)
    val rack = combineRacks(place.base, a, b).rack
    assertEquals(rack, combineRacks(place.base, b, a).rack, "the sides matter: $why")
    val known = place.known + remote.known
    rack.check(known, why)
    if (place.base == null) rack.checkUsedUp(mine.rack, theirs.rack, why)
    for (one in rack.pieces.filter { it.removed != null && !it.checkLeftovers }) {
      checkGone(one.id, place, remote, why)
      checkGone(one.id, remote, place, why)
    }
    if (answered) place.base = rack
    for (one in listOf(place, remote)) {
      one.device.rack = rack
      one.device.at = maxOf(a.changedAtMillis, b.changedAtMillis)
      one.known = known
    }
  }

  /** With nothing agreed, a piece that either side used up never comes back without a word. */
  private fun Rack.checkUsedUp(one: Rack, two: Rack, why: String) {
    for (piece in pieces.filter { it.removed == null && !it.checkLeftovers }) {
      val was = listOf(one, two).mapNotNull { r -> r.pieces.find { it.id == piece.id }?.removed }
      assertTrue(was.none { it.reason == RemovalReason.USED }, "${piece.id} is back: $why")
    }
  }

  /**
   * The piece [id] is removed without a word, so [one] didn't have it in the shop knowing of all
   * its cuts. What was taken away by hand is gone, though, unless [one] cut it since and [other]
   * had a cut of its own before: nothing tells who was first then.
   */
  private fun checkGone(id: String, one: Place, other: Place, why: String) {
    val (here, there) = listOf(one, other).map { p -> p.device.rack.pieces.find { it.id == id } }
    if (here == null || there?.removed == null || here.removed != null) return
    if (!one.known.of(id).containsAll(other.known.of(id))) return
    val byHand = there.removed.atMillis != there.cutAtMillis
    val known = setOf(agreedCut(id, one, other), here.cutAtMillis)
    assertTrue(byHand && there.cutAtMillis in known, "$id is gone from ${one.device.name}: $why")
  }

  private fun agreedCut(id: String, one: Place, other: Place): Long? =
    listOf(one, other)
      .first { it.device.name != "remote" }
      .base
      ?.pieces
      ?.find { it.id == id }
      ?.cutAtMillis

  private fun Device.checkOne(random: Random) {
    val piece = rack.pieces.filter { it.checkLeftovers }.randomOrNull(random) ?: return
    rack = rack.leftoversChecked(piece.id)
  }

  /** A piece that was used up has some left after all, and is often cut at once. */
  private fun Device.putOneBack(random: Random, now: Long) {
    val piece = rack.pieces.filter { it.removed != null }.randomOrNull(random) ?: return
    val back = rack.restore(piece.id)
    val cut = RecordedCuts(piece.size, listOf(piece.size))
    rack = if (random.nextBoolean()) back.cut(piece.id, cut, ::newId, now) else back
    at = now
  }

  private fun run(seed: Int): Known {
    val random = Random(seed)
    val remote = Place("remote", Rack(lumber))
    val places = listOf("a", "b", "c").map { Place(it, Rack(lumber)) }
    repeat(STEPS) { step ->
      val why = "seed $seed, step $step"
      val place = places.random(random)
      val was = place.device.rack
      place.device.step(random, step + 1L)
      if (random.nextInt(4) == 0) place.device.checkOne(random)
      if (random.nextInt(4) == 0) place.device.putOneBack(random, step + 1L)
      for (piece in was.pieces) {
        place.known = place.known.after(piece, place.device.rack.piece(piece.id))
      }
      if (random.nextInt(4) == 0) {
        // Now and then it joins again, and nothing is agreed.
        if (random.nextInt(8) == 0) place.base = null
        sync(place, remote, why, answered = random.nextBoolean())
      }
    }
    // A lost claim that one device still tells of can come back once, and then goes round again.
    repeat(3) { places.forEach { sync(it, remote, "seed $seed, at the end") } }
    assertEquals(1, places.map { it.device.rack }.toSet().size, "devices differ: seed $seed")
    return remote.known
  }

  @Test
  fun aPieceCutApartIsFlaggedUntilItIsChecked() {
    val ends = List(RUNS) { run(it) }
    val apart = ends.sumOf { it.apart.size }
    assertTrue(apart > RUNS, "only $apart pairs of cuts were made apart")
    assertTrue(ends.sumOf { it.checked.size } > RUNS / 10, "hardly any were checked")
  }
}
