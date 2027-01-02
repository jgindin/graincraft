package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.stock.BoardBuild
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What devices do to one rack, at random, and what always holds of their boards. */
abstract class RandomDevicesBase : BuildCombineBase() {
  private val designs = listOf(first, second, first.copy(id = "third"))
  private val strips = stripsFor(first)

  /** One device: what it has, and when it was last changed there. */
  protected class Device(val name: String, var rack: Rack, var at: Long)

  /** Lumber enough for two boards at once. */
  protected val lumber = rackW.pieces + PlanExamples.map3 + wal7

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

  /** One change made on this device, at [now] by its clock. */
  protected fun Device.step(random: Random, now: Long) {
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
      else -> {
        val left = piece.size.takeIf { random.nextInt(3) > 0 }
        cut(piece.id, RecordedCuts(left, listOf(piece.size)), ::newId, now)
      }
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

  protected fun Rack.checkClaims(why: String) {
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

  protected fun BoardBuild.checkStrips(why: String) {
    val claimed = pieces.values.filter { it.isClaim }.flatMap { it.sections }.flatMap { it.strips }
    val cut = cuts.flatMap { held(it) }
    val all = claimed.map { it.stripId } + cut + missing().map { it.id }
    assertEquals(strips.map { it.id }.sorted(), all.sorted(), "a strip is lost or twice: $why")
    for (one in cuts) assertTrue(held(one).none { it in one.spoiled }, why)
  }
}
