package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.stock.BuildTestBase
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.changeStrips
import com.gindin.graincraft.core.stock.claim
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.held
import com.gindin.graincraft.core.stock.markBuilt
import com.gindin.graincraft.core.stock.missing
import com.gindin.graincraft.core.stock.planAgain
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.recordCuts
import com.gindin.graincraft.core.stock.release
import com.gindin.graincraft.core.stock.stop
import com.gindin.graincraft.core.stock.stripsFor
import com.gindin.graincraft.core.stock.walnutOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Example W's lumber on two devices. First, when [started], holds both pieces. */
abstract class BuildCombineBase : BuildTestBase() {
  protected val started = rackW.started(first, "1")

  /** The large strip, which `WAL 9` gives, and the three small ones from `WAL 14`. */
  protected val walnut = walnutOf(first).map { it.id }

  /** As [PlanExamples.wal14], for two devices to take different pieces. */
  protected val wal7 = walnut(7, PlanExamples.wal14.size)

  protected fun combine(
    base: Rack?,
    a: Rack,
    b: Rack,
    aAt: Long = 1,
    bAt: Long = 2,
  ): Rack = combineBothWays(base, a, b, aAt, bAt).rack

  protected fun Rack.cut9(build: String, at: Long = 20): Rack =
    recordCuts(build, "wal9", RecordedCuts(null), ::newId, at)

  /** Claims this one piece for what the board is missing. */
  protected fun Rack.claiming(build: String, pieceId: String, at: Long): Rack =
    claim(build, planLumber(build(build).missing(), listOf(piece(pieceId)), profile), at)

  protected fun Rack.lost(build: String, piece: String) = build(build).pieces.getValue(piece).lost

  protected fun List<StripNeed>.change(id: Int, f: (StripNeed) -> StripNeed) = map {
    if (it.id == id) f(it) else it
  }
}

/** Claims and cuts that two devices made for one board. */
class BuildCombineTest : BuildCombineBase() {
  @Test
  fun aRackWithNoBoardsChangesNothing() {
    val cut = started.cut14("1")
    for (rack in listOf(started, cut, cut.stop("1").started(second, "2"))) {
      assertEquals(rack.builds, combine(rackW, rackW, rack).builds)
      assertEquals(rack.builds, combine(null, rackW, rack).builds)
      assertEquals(rack.builds, combine(null, Rack(), rack).builds)
    }
  }

  @Test
  fun twoPiecesOfOneBoardCutOnTwoDevices() {
    val result = combine(started, started.cut14("1", at = 30), started.cut9("1"))
    assertEquals(listOf("wal9", "wal14"), result.build("1").cuts.map { it.pieceId })
    assertEquals(emptyMap(), result.build("1").pieces)
    assertEquals(emptyList(), result.build("1").missing().walnut())
    assertFalse(result.pieces.any { it.checkLeftovers })
  }

  @Test
  fun aStoppedBoardIsGone() {
    assertEquals(emptyList(), combine(started, started.stop("1"), started).builds)
    val cut = started.cut14("1")
    assertEquals(emptyList(), combine(cut, cut.stop("1"), cut).builds)
  }

  @Test
  fun aBoardStoppedOnOneAndCutOnTheOtherStays() {
    val cut = started.cut14("1")
    val result = combine(started, started.stop("1"), cut)
    assertEquals(cut.builds, result.builds)
    assertEquals(cut.pieces.map { it.id }.toSet(), result.pieces.map { it.id }.toSet())
  }

  /** With no agreed rack nobody can tell that it was stopped. */
  @Test
  fun joiningKeepsTheBoardsOfBothSides() {
    val cut = started.cut14("1")
    val there = Rack(listOf(wal7)).started(second, "2")
    val result = combine(null, cut, there)
    assertEquals(cut.build("1"), result.build("1"))
    assertEquals(there.build("2"), result.build("2"))
  }

  /** As after a rack that couldn't be read: that device has forgotten the cuts, not stopped. */
  @Test
  fun aRackStartedAfreshStopsNoBoard() {
    val cut = started.cut14("1")
    assertEquals(cut.builds, combine(cut, Rack(), cut).builds)
    assertEquals(cut.builds, combine(cut, Rack(listOf(wal7)), cut).builds)
  }

  /** The strips are the same, so those that were cut are had, and the new claim on them goes. */
  @Test
  fun plannedAgainWhileTheOtherRecordsCuts() {
    val again = started.planAgain("1", stripsFor(first), profile, 30)
    val result = combine(started, again, started.cut14("1"))
    val build = result.build("1")
    assertEquals(walnut.drop(1), build.cutFrom("wal14"))
    assertEquals(LostReason.CHANGED, result.lost("1", "wal14"))
    assertEquals(setOf("wal9"), result.claims().keys)
    assertEquals(emptyList(), build.missing().walnut())
  }

  @Test
  fun plannedAgainForOtherStripsWhileTheOtherRecordsCuts() {
    val strips = stripsFor(first).change(walnut[1]) { it.copy(width = it.width - inch(0, 1, 4)) }
    val again = started.planAgain("1", strips, profile, 30)
    val changed = again.build("1").strips.walnut()[1]
    val result = combine(started, again, started.cut14("1"))
    val build = result.build("1")
    // Strips alike may have changed places, so which two it is says nothing.
    assertEquals(2, build.cutFrom("wal14").size)
    assertEquals(listOf(changed), build.missing().walnut())
    // The strip that isn't wanted is on the bench, and serves when the design changes back.
    val back = result.changeStrips("1", stripsFor(first)).build("1")
    assertEquals(3, back.cutFrom("wal14").size)
  }

  @Test
  fun theEndOfACutPieceStaysClaimed() {
    val base = started.cut14("1", setOf(walnut[1]))
    val claimed = base.claiming("1", "wal14", 30)
    val result = combine(base, claimed, base.cut9("1", 25))
    assertEquals(setOf("wal14"), result.claims().keys)
    assertEquals(claimed.build("1").pieces["wal14"], result.build("1").pieces["wal14"])
    assertEquals(2, result.build("1").cuts.size)
  }

  /** Whatever else became of the claim on the other device, the piece was cut for it. */
  @Test
  fun aCutEndsItsClaimHoweverTheOtherSideLostIt() {
    for (reason in LostReason.entries) {
      val lost = started.release("1", "wal14", reason)
      val result = combine(started, lost, started.cut14("1"))
      assertEquals(setOf("wal9"), result.build("1").pieces.keys, "$reason")
      assertEquals(emptyList(), result.build("1").missing().walnut(), "$reason")
    }
  }

  @Test
  fun aReleasedPieceStaysReleased() {
    val released = started.release("1", "wal14", LostReason.RELEASED)
    val result = combine(started, released, started.cut9("1"), aAt = 1, bAt = 9)
    assertEquals(emptyMap(), result.claims())
    assertEquals(walnut.drop(1), result.build("1").missing().walnut().map { it.id })
    // A later claim is another one.
    val again = released.claiming("1", "wal14", 40)
    assertEquals(setOf("wal14"), combine(started, again, released).claims().keys - "wal9")
  }

  @Test
  fun aStripSpoiledOnEitherSideIsSpoiled() {
    val cut = started.cut14("1")
    fun spoiling(vararg ids: Int) =
      cut.copy(
        builds =
          cut.builds.map { b -> b.copy(cuts = b.cuts.map { it.copy(spoiled = ids.toSet()) }) },
      )
    val result = combine(cut, spoiling(walnut[1]), spoiling(walnut[3]))
    val one = result.build("1").cuts.single()
    assertEquals(setOf(walnut[1], walnut[3]), one.spoiled)
    assertEquals(listOf(walnut[2]), result.build("1").cutFrom("wal14"))
  }

  @Test
  fun theNewerOfTwoPlansGivesTheStrips() {
    fun again(by: Int, at: Long) =
      started.planAgain(
        "1",
        stripsFor(first).map { it.copy(length = it.length - inch(by)) },
        profile,
        at,
      )
    val a = again(1, 30)
    val b = again(2, 31)
    assertEquals(b.build("1").strips, combine(started, a, b).build("1").strips)
    assertEquals(a.build("1").strips, combine(started, a, b, aAt = 7).build("1").strips)
    assertEquals(a.build("1").strips, combine(started, a, started).build("1").strips)
  }

  @Test
  fun aBuiltBoardIsBuiltWhateverTheOtherSideDid() {
    val base = started.cut14("1")
    val built = base.release("1", "wal9", LostReason.RELEASED).markBuilt("1", 40)
    val cut = combine(base, built, base.cut9("1", 25))
    assertEquals(40, cut.build("1").builtAtMillis)
    assertEquals(walnut.take(1), cut.build("1").cutFrom("wal9"))
    // Built, it holds nothing.
    val again = base.planAgain("1", stripsFor(first), profile, 30)
    val planned = combine(base, built, again, aAt = 1, bAt = 9)
    assertEquals(40, planned.build("1").builtAtMillis)
    assertEquals(LostReason.RELEASED, planned.lost("1", "wal9"))
    val later = base.release("1", "wal9", LostReason.RELEASED).markBuilt("1", 50)
    assertEquals(40, combine(base, built, later).build("1").builtAtMillis)
  }
}

/** Which board a piece goes to, and which of two boards of one design stays. */
class BoardsApartTest : BuildCombineBase() {
  @Test
  fun aPieceClaimedByTwoBoardsGoesToTheOneStartedFirst() {
    fun both(firstAt: Long, secondAt: Long): Rack =
      combine(rackW, started(first, "1", firstAt), started(second, "2", secondAt))
    for ((rack, holder) in listOf(both(10, 9) to "2", both(9, 10) to "1", both(9, 9) to "1")) {
      val loser = if (holder == "1") "2" else "1"
      assertEquals(mapOf("wal14" to holder, "wal9" to holder), rack.claims().ids())
      assertEquals(LostReason.CLAIMED_ELSEWHERE, rack.lost(loser, "wal14"))
      assertEquals(4, rack.build(loser).missing().walnut().size)
      assertEquals(emptyList(), rack.build(holder).missing().walnut())
    }
  }

  private fun started(design: BoardDesign, id: String, at: Long) = rackW.started(design, id, at)

  @Test
  fun ofTwoBoardsOfOneDesignNotCutTheEarlierStays() {
    val earlier = started(first, "2", 9)
    assertEquals(earlier.builds, combine(rackW, started, earlier).builds)
    val lower = started(first, "0", 10)
    assertEquals(lower.builds, combine(rackW, started, lower).builds)
  }

  @Test
  fun ofTwoBoardsOfOneDesignTheOneWithCutsStays() {
    val earlier = started(first, "2", 9)
    val cut = started.cut14("1")
    val result = combine(rackW, cut, earlier)
    assertEquals(cut.builds, result.builds)
    assertEquals(mapOf("wal9" to "1"), result.claims().ids())
  }

  @Test
  fun twoBoardsOfOneDesignBothCutBothStay() {
    val result = combine(rackW, started.cut14("1"), started(first, "2", 9).cut9("2"))
    assertEquals(listOf("2", "1"), result.builds.map { it.id })
    assertEquals(walnut.drop(1), result.build("1").cutFrom("wal14"))
    assertEquals(walnut.take(1), result.build("2").cutFrom("wal9"))
    // Each has cut the piece that the other still held.
    assertEquals(LostReason.REMOVED, result.lost("1", "wal9"))
    assertEquals(LostReason.CHANGED, result.lost("2", "wal14"))
    assertEquals(emptyMap(), result.claims())
  }

  @Test
  fun aBuiltBoardLeavesRoomForASecondOfItsDesign() {
    val built = started.cut14("1").cut9("1").markBuilt("1", 40)
    val again = combine(built, built.started(first, "2", 50), built)
    assertEquals(listOf("1", "2"), again.builds.map { it.id })
  }

  @Test
  fun aClaimOnAPieceTheOtherSideChangedIsLost() {
    val removed = rackW.remove("wal14", RemovalReason.DISCARDED, "", 5)
    assertEquals(LostReason.REMOVED, combine(rackW, removed, started).lost("1", "wal14"))
    // Nothing was sawn off it, so only its time tells.
    val whole = RecordedCuts(PlanExamples.wal14.size)
    val cut = rackW.cut("wal14", whole, ::newId, 5)
    val result = combine(rackW, cut, started)
    assertEquals(LostReason.CHANGED, result.lost("1", "wal14"))
    assertEquals(mapOf("wal9" to "1"), result.claims().ids())
    assertFalse(result.piece("wal14").checkLeftovers)
  }

  /** An edit is no cut, so the board keeps the piece and its tab says if it no longer fits. */
  @Test
  fun aClaimOnAPieceTheOtherSideEditedStands() {
    val small = PlanExamples.wal14.size.copy(length = inch(12))
    val edited = rackW.edit("wal14", small, "bin 2", null, "")
    val result = combine(rackW, edited, started)
    assertEquals(setOf("wal9", "wal14"), result.claims().keys)
    assertEquals(small, result.piece("wal14").size)
  }

  /** The reason is told as it is now known, except that what the owner released stays that. */
  @Test
  fun aLostClaimIsToldByTheWeightiestReason() {
    val whole = RecordedCuts(PlanExamples.wal14.size)
    fun after(lost: LostReason, change: Rack.() -> Rack): LostReason? {
      val rack = started.release("1", "wal14", lost)
      return combine(rack, rack.change(), rack).lost("1", "wal14")
    }
    val cut: Rack.() -> Rack = { cut("wal14", whole, ::newId, 30) }
    val remove: Rack.() -> Rack = { remove("wal14", RemovalReason.USED, "", 30) }
    assertEquals(LostReason.CLAIMED_ELSEWHERE, after(LostReason.CLAIMED_ELSEWHERE) { this })
    assertEquals(LostReason.CHANGED, after(LostReason.CLAIMED_ELSEWHERE, cut))
    assertEquals(LostReason.REMOVED, after(LostReason.CHANGED, remove))
    assertEquals(LostReason.REMOVED, after(LostReason.REMOVED, cut))
    assertEquals(LostReason.RELEASED, after(LostReason.RELEASED, cut))
    assertEquals(LostReason.RELEASED, after(LostReason.RELEASED, remove))
  }
}

/** One strip of a board in two places, and one number for two strips. */
class StripsApartTest : BuildCombineBase() {
  /** First with nothing claimed yet, and a second piece like `WAL 14`. */
  private val bare =
    started
      .copy(pieces = started.pieces + wal7)
      .release("1", "wal14", LostReason.RELEASED)
      .release("1", "wal9", LostReason.RELEASED)

  @Test
  fun aStripClaimedTwiceStaysInTheLowerPiece() {
    // WAL 9 gives the large strip, and WAL 7 could give all four.
    val result = combine(bare, bare.claiming("1", "wal9", 30), bare.claiming("1", "wal7", 31))
    val build = result.build("1")
    // By their ids, wal7 comes before wal9.
    assertEquals(walnut, build.stripsIn("wal7").sorted())
    assertEquals(setOf("wal7"), result.claims().keys)
    assertEquals(LostReason.RELEASED, result.lost("1", "wal9"))
    assertEquals(emptyList(), build.missing().walnut())
  }

  @Test
  fun aClaimKeepsTheStripsNothingElseGives() {
    val small = bare.changeStrips("1", stripsFor(first))
    val three = small.build("1").strips.filter { it.id != walnut[0] }
    val a = small.claim("1", planLumber(three.walnut(), listOf(small.piece("wal14")), profile), 30)
    val result = combine(small, a, small.claiming("1", "wal7", 31))
    assertEquals(walnut.drop(1), result.build("1").stripsIn("wal14").sorted())
    assertEquals(walnut.take(1), result.build("1").stripsIn("wal7"))
    assertEquals(emptyList(), result.build("1").missing().walnut())
  }

  @Test
  fun aStripInACutIsNotClaimed() {
    val cut =
      bare
        .claiming("1", "wal7", 31)
        .recordCuts("1", "wal7", RecordedCuts(null, spoiled = setOf(walnut[1])), ::newId, 32)
    val result = combine(bare, bare.claiming("1", "wal14", 30), cut)
    assertEquals(listOf(walnut[1]), result.build("1").stripsIn("wal14"))
    assertEquals(walnut - walnut[1], result.build("1").cutFrom("wal7"))
  }

  /** Both plans give their new strip one number, and only one of the two was cut. */
  @Test
  fun aCutStripCountsOnlyForTheStripItIs() {
    val narrow = stripsFor(first).change(walnut[1]) { it.copy(width = it.width - inch(0, 1, 4)) }
    val short = stripsFor(first).change(walnut[1]) { it.copy(length = inch(20)) }
    val a = started.planAgain("1", narrow, profile, 30)
    val b = started.planAgain("1", short, profile, 31)
    val number = a.build("1").strips.walnut()[1].id
    assertEquals(number, b.build("1").strips.walnut()[1].id)
    val from = b.build("1").pieces.entries.single { number in b.build("1").stripsIn(it.key) }.key
    val size = b.piece(from).size
    val cut = b.recordCuts("1", from, RecordedCuts(size), ::newId, 40)

    val result = combine(started, a, cut, aAt = 9)
    assertEquals(narrow.walnut()[1].width, result.build("1").missing().walnut().single().width)
    assertEquals(number, result.build("1").missing().walnut().single().id)
    // It is a good strip all the same.
    val back = result.changeStrips("1", short).build("1")
    assertTrue(inch(20) !in back.missing().walnut().map { it.length })
    val newer = combine(started, a, cut)
    assertTrue(number in newer.build("1").cutFrom(from))
  }

  /** The earlier of two cuts holds a strip only if it is that strip. */
  @Test
  fun aCutStripCountsThoughAnEarlierOneHasItsNumber() {
    val cut = started.cut14("1")
    val right = cut.build("1").cuts.single()
    val other =
      right.copy(
        id = "other",
        cutAtMillis = 5,
        strips = right.strips.map { it.copy(length = inch(20)) },
      )
    val there = started.copy(builds = started.builds.map { it.copy(cuts = listOf(other)) })
    val build = combine(started, cut, there).build("1")
    assertEquals(walnut.drop(1).toSet(), build.held(right))
    assertEquals(emptySet(), build.held(other))
  }

  private fun claimWith(change: (StripNeed) -> StripNeed?): Rack {
    val strips = started.build("1").strips.mapNotNull { if (it.id == walnut[2]) change(it) else it }
    return started.copy(builds = started.builds.map { it.copy(strips = strips) }).settled()
  }

  @Test
  fun aClaimForOtherStripsIsLost() {
    fun lost(change: (StripNeed) -> StripNeed?) = claimWith(change).lost("1", "wal14")
    assertNull(lost { it })
    assertEquals(LostReason.CHANGED, lost { null })
    assertEquals(LostReason.CHANGED, lost { it.copy(woodId = "hard-maple") })
    assertEquals(LostReason.CHANGED, lost { it.copy(width = it.width + inch(0, 1, 16)) })
    assertEquals(LostReason.CHANGED, lost { it.copy(height = it.height - inch(0, 1, 16)) })
    assertEquals(LostReason.CHANGED, lost { it.copy(length = it.length + inch(0, 1, 16)) })
    // Each strip lies one way in the piece, and may not lie the other.
    val ways =
      listOf(PartOrientation.EDGE_ON, PartOrientation.FLAT).map { way ->
        lost { it.copy(orientation = way) }
      }
    assertEquals(setOf(null, LostReason.CHANGED), ways.toSet())
    assertNull(claimWith { null }.lost("1", "wal9"), "the other claim is for the same strips")
  }
}

/**
 * Three devices apart. What one pair of them settled is not taken up again when the third joins, so
 * a board can lose a piece to one that then gives way itself. Nothing cut depends on it.
 */
class ThreeDevicesTest : BuildCombineBase() {
  private fun Rack.and(other: Rack) = combine(rackW, this, other)

  @Test
  fun aPieceLostToABoardThatThenGivesWayIsFree() {
    val a = rackW.started(first, "a", 10)
    val b = rackW.started(second, "b", 20)
    // The same design as a's, started earlier, and nothing in the rack held for it.
    val c = Rack(rackW.pieces).started(first, "c", 5).changeStrips("c", stripsFor(first))
    val late = a.and(b).and(c)
    assertEquals(listOf("c", "b"), late.builds.map { it.id })
    assertEquals(emptyMap(), late.claims())
    assertEquals(LostReason.CLAIMED_ELSEWHERE, late.lost("b", "wal14"))
    val early = a.and(c).and(b)
    assertEquals(mapOf("wal14" to "b", "wal9" to "b"), early.claims().ids())
    assertEquals(
      late.builds.map { it.strips to it.cuts },
      early.builds.map { it.strips to it.cuts },
    )
  }
}
