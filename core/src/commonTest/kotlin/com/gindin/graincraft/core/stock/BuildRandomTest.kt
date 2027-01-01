package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.design.WorkspaceJson
import com.gindin.graincraft.core.units.Length
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val RUNS = 60
private const val STEPS = 40
private const val CLOCK = 4L

/** Long runs of what an owner can do, in any order: no wood and no strip is lost track of. */
class BuildRandomTest : BuildTestBase() {
  private val designs = listOf(first, second, first.copy(id = "third"))

  /** Every time a board claimed a piece, by the two and when. */
  private val claimed = mutableSetOf<Triple<String, String, Long>>()

  /** As the app does: a change that is refused leaves the rack as it was. */
  private fun Rack.attempt(change: Rack.() -> Rack): Rack =
    try {
      change()
    } catch (_: IllegalArgumentException) {
      this
    }

  private fun Random.size(): PieceSize {
    val width = inch(0, 1, 2) * nextInt(3, 16)
    return PlanExamples.surfaced(inch(1, 3, 4), width, inch(nextInt(15, 75)))
  }

  /** As often as not the design as it was, or one narrower change to it, so that both come back. */
  private fun Random.strips() =
    when (nextInt(4)) {
      0 -> stripsFor(first)
      1 -> stripsFor(first).map { it.copy(width = it.width - Length(1)) }
      else ->
        stripsFor(first)
          .filter { nextInt(8) > 0 }
          .map { if (nextInt(8) == 0) it.copy(length = it.length + inch(1)) else it }
    }

  /** A strip on the bench is never to be cut again while the board wants one just like it. */
  private fun BoardBuild.checkSpares() {
    fun StripNeed.alike() = copy(id = 0, panelNames = emptyList())
    val spares = cuts.flatMap { cut ->
      val taken = held(cut) + cut.spoiled
      cut.strips.filter { it.id !in taken }
    }
    val have = cuts.flatMap { held(it) }.toSet()
    val needed = strips.filter { it.id !in have }.map { it.alike() }.toSet()
    for (spare in spares) assertTrue(spare.alike() !in needed, "a good strip is cut again")
  }

  private fun Rack.step(random: Random, now: Long): Rack =
    if (random.nextInt(13) < 5) changePiece(pieces.random(random), random, now)
    else changeBoard(builds.randomOrNull(random), random, now)

  private fun Rack.changePiece(piece: StockPiece, random: Random, now: Long): Rack =
    when (random.nextInt(5)) {
      0 -> add(NewPiece(piece.woodId, random.size()), 1, ::newId, now)
      1 -> edit(piece.id, random.size(), "", null, "")
      2 -> remove(piece.id, RemovalReason.DISCARDED, "", now)
      3 -> restore(piece.id)
      else ->
        cut(piece.id, RecordedCuts(piece.size, listOf(piece.size)), ::newId, now).also {
          assertTrue(it.piece(piece.id).cutAfter(piece))
        }
    }

  private fun Rack.changeBoard(build: BoardBuild?, random: Random, now: Long): Rack {
    val id = build?.id ?: "none"
    return when (random.nextInt(8)) {
      0 -> start(newId(), designs.random(random), planned(first), now)
      1 -> record(random, now)
      2 ->
        planAgain(id, random.strips(), profile, now).also {
          it.checkClaimedAfter(this, id)
          it.build(id).checkSpares()
        }
      3 -> release(id, pieces.random(random).id, LostReason.entries.random(random))
      4 -> releaseMisfits(pieces.random(random).id, profile)
      5 -> if (random.nextInt(3) == 0) stop(id) else this
      6 -> markBuilt(id, now)
      else -> claim(id, planLumber(build?.missing().orEmpty(), unclaimed(), profile), now)
    }
  }

  /** It claims every piece afresh, so a claim with the time it had before is not a new one. */
  private fun Rack.checkClaimedAfter(before: Rack, id: String) {
    for ((pieceId, claim) in build(id).pieces.filterValues { it.isClaim }) {
      assertTrue(Triple(id, pieceId, claim.claimedAtMillis) !in claimed, "claimed twice at a time")
      val old = before.build(id).pieces[pieceId]?.claimedAtMillis ?: continue
      assertTrue(claim.claimedAtMillis > old)
    }
  }

  private fun Rack.checkClaims(before: Rack) {
    for (build in builds) {
      val old = before.builds.find { it.id == build.id }
      for ((pieceId, claim) in build.pieces.filterValues { it.isClaim }) {
        val isNew = claimed.add(Triple(build.id, pieceId, claim.claimedAtMillis))
        assertTrue(isNew || old?.pieces?.get(pieceId) == claim, "claimed twice at a time")
      }
      for (cut in build.cuts) {
        assertTrue(Triple(build.id, cut.pieceId, cut.claimedAtMillis) in claimed)
        // What was cut stays as it was, whatever the board wants now.
        val was = old?.cuts?.find { it.id == cut.id } ?: continue
        assertEquals(was, cut)
      }
      val spent = build.cuts.map { it.pieceId to it.claimedAtMillis }
      assertEquals(spent.size, spent.toSet().size, "two cuts are of one claim")
      assertTrue(build.pieces.none { (id, claim) -> id to claim.claimedAtMillis in spent })
    }
  }

  private fun Rack.record(random: Random, now: Long): Rack {
    val (pieceId, build) = claims().entries.randomOrNull(random) ?: return this
    val held = build.pieces.getValue(pieceId)
    val left = leftovers(piece(pieceId).size, held.sections, profile)
    val spoiled = build.stripsIn(pieceId).filter { random.nextInt(4) == 0 }.toSet()
    val cuts = RecordedCuts(left.end, left.edges.filterNotNull(), spoiled)
    return recordCuts(build.id, pieceId, cuts, ::newId, now).also {
      assertTrue(it.piece(pieceId).cutAfter(piece(pieceId)))
    }
  }

  private fun StockPiece.cutAfter(before: StockPiece) =
    (cutAtMillis ?: -1) > (before.cutAtMillis ?: -1)

  private fun Rack.checkCutTimes(before: Rack) {
    for (piece in before.pieces) {
      val now = piece(piece.id)
      assertTrue(now.cutAtMillis == piece.cutAtMillis || now.cutAfter(piece), "cut in the past")
    }
    for (build in builds) {
      for ((pieceId, claim) in build.pieces.filterValues { it.isClaim }) {
        assertEquals(piece(pieceId).cutAtMillis, claim.pieceCutAtMillis, "cut since the claim")
      }
    }
  }

  private fun List<PlanSection>.placedIds() = flatMap { it.strips }.map { it.stripId }

  private fun Rack.check() {
    val held =
      builds
        .filter { it.inProgress }
        .flatMap { b ->
          b.pieces.filterValues { it.isClaim }.keys.map { it to b.id }
        }
    assertEquals(held.size, held.map { it.first }.toSet().size, "a piece is held twice")
    assertEquals(held.toMap(), claims().ids())
    for (build in builds) {
      val placed =
        (build.pieces.values.filter { it.isClaim }.flatMap { it.sections }.flatMap { it.strips } +
            build.cuts.flatMap { cut ->
              cut.sections.flatMap { it.strips }.filter { it.stripId in build.held(cut) }
            })
          .map { it.stripId }
      for (cut in build.cuts) {
        assertEquals(cut.sections.placedIds().toSet(), cut.strips.map { it.id }.toSet())
        assertTrue(cut.sections.placedIds().containsAll(cut.spoiled))
        assertTrue(build.held(cut).none { it in cut.spoiled })
      }
      val all = placed + build.missing().map { it.id }
      assertEquals(build.strips.map { it.id }.sorted(), all.sorted(), "a strip is lost or twice")
      val shown = planOf(build)
      val inPlan = shown.pieces.flatMap { it.gives }.map { it.stripId }
      assertEquals(placed.sorted(), inPlan.sorted(), "the plan shows other strips")
      for (cut in build.cuts) {
        val asCut = shown.pieces.filter { it.cut && it.piece.id == cut.pieceId }
        assertTrue(asCut.any { it.sections == cut.sections && it.piece.size == cut.from })
      }
    }
    assertEquals(emptySet(), duplicateLabels())
    val text = WorkspaceJson.json.encodeToString(Rack.serializer(), this)
    assertEquals(this, WorkspaceJson.json.decodeFromString(Rack.serializer(), text))
  }

  /** Which of the cases that matter most this board is in, or has come to since [before]. */
  private fun BoardBuild.reached(before: BoardBuild?): Set<String> = buildSet {
    val times = cuts.groupingBy { it.pieceId }.eachCount()
    if (times.keys.any { pieces[it]?.isClaim == true }) add("end claimed")
    if (times.values.any { it > 1 }) add("cut twice")
    assertEquals(cuts.size, cuts.map { it.id }.toSet().size)
    for (cut in cuts) {
      val held = held(cut)
      if (cut.spoiled.isNotEmpty() && held.isNotEmpty()) add("spoiled")
      if (held.size + cut.spoiled.size < cut.strips.size) add("spare")
      val had = before?.cuts?.find { it.id == cut.id }?.let(before::held) ?: held
      if (!had.containsAll(held)) add("wanted again")
    }
  }

  @Test
  fun nothingIsLostTrackOf() {
    val seen = mutableSetOf<String>()
    repeat(RUNS) { seed ->
      val random = Random(seed)
      var rack = rackW.copy(pieces = rackW.pieces + PlanExamples.map3)
      val labels = rack.pieces.associate { it.id to it.label }.toMutableMap()
      claimed.clear()
      repeat(STEPS) {
        // A clock that stands still most of the time, and goes back as often as on.
        val next = rack.attempt { step(random, random.nextLong(CLOCK)) }
        next.check()
        next.checkClaims(rack)
        next.checkCutTimes(rack)
        // A piece keeps its label for good, and a new piece's was never any other's.
        for (piece in next.pieces) {
          val label = labels[piece.id]
          if (label == null) assertTrue(piece.label !in labels.values)
          assertEquals(label ?: piece.label, piece.label)
          labels[piece.id] = piece.label
        }
        for (build in next.builds) seen += build.reached(rack.builds.find { it.id == build.id })
        if (next.builds.count { it.inProgress && next.claims().containsValue(it) } > 1)
          seen += "two"
        if (next.builds.any { !it.inProgress }) seen += "built"
        rack = next
      }
    }
    assertEquals(
      setOf("end claimed", "cut twice", "spoiled", "spare", "wanted again", "two", "built"),
      seen,
      "the runs never got that far",
    )
  }
}
