package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.changeStrips
import com.gindin.graincraft.core.stock.claim
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.held
import com.gindin.graincraft.core.stock.missing
import com.gindin.graincraft.core.stock.planAgain
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.recordCuts
import com.gindin.graincraft.core.stock.release
import com.gindin.graincraft.core.stock.stripsFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
