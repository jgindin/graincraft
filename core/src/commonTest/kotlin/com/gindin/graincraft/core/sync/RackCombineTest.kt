package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.stock.NewPiece
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.duplicateLabels
import com.gindin.graincraft.core.stock.leftoversChecked
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** Combines both ways round, and the result with itself; all must agree. */
internal fun combineBothWays(
  base: Rack?,
  a: Rack,
  b: Rack,
  aAt: Long = 1,
  bAt: Long = 2,
): CombinedRack {
  val result = combineRacks(base, RackSide(a, aAt), RackSide(b, bAt))
  assertEquals(result, combineRacks(base, RackSide(b, bAt), RackSide(a, aAt)))
  for (agreed in listOf(base, result.rack, null)) {
    val again = combineRacks(agreed, RackSide(result.rack, 3), RackSide(result.rack, 4))
    assertEquals(CombinedRack(result.rack, emptyList(), emptyList()), again)
  }
  assertEquals(result.rack, result.rack.settled())
  assertEquals(emptySet(), result.rack.duplicateLabels())
  return result
}

abstract class RackCombineBase {
  protected fun size(length: Int) =
    PieceSize(PieceThickness.Surfaced(Length.inches(1)), Length.inches(4), Length.inches(length))

  protected fun Rack.plus(id: String, at: Long, wood: String = "black-walnut") =
    add(NewPiece(wood, size(20)), 1, { id }, at)

  protected fun Rack.cutOff(parent: String, id: String, at: Long, was: Int = 20) =
    cut(parent, RecordedCuts(size(was), listOf(size(5))), { id }, at)

  protected fun combine(
    base: Rack?,
    a: Rack,
    b: Rack,
    aAt: Long = 1,
    bAt: Long = 2,
  ): CombinedRack = combineBothWays(base, a, b, aAt, bAt)

  protected fun Rack.piece(id: String): StockPiece = pieces.single { it.id == id }

  protected fun Rack.labels() = pieces.associate { p ->
    p.id to p.label.toString() + (p.relabelFrom?.let { " from $it" } ?: "")
  }

  protected val agreed = Rack().plus("old", 1).copyNumber(14)

  private fun Rack.copyNumber(n: Int) =
    copy(pieces = pieces.map { it.copy(label = PieceLabel("WAL", listOf(n))) })
}

/** Which piece keeps a label. */
class RackLabelCombineTest : RackCombineBase() {
  @Test
  fun theDesignsExample() {
    val laptop = agreed.plus("l1", 1000).plus("l2", 1005)
    val phone = agreed.plus("p1", 1002)
    val result = combine(agreed, laptop, phone)
    assertEquals(
      mapOf("old" to "WAL 14", "l1" to "WAL 15", "l2" to "WAL 16", "p1" to "WAL 17 from WAL 15"),
      result.rack.labels(),
    )
    assertEquals(listOf("p1"), result.relabelled.map { it.id })
    assertEquals(emptyList(), result.choices)
  }

  @Test
  fun childrenFollowARenumberedParent() {
    val laptop = agreed.plus("l1", 1000)
    val phone =
      agreed.plus("p1", 1002).cutOff("p1", "p1a", 1003).cutOff("p1a", "p1b", 1004, was = 5)
    assertEquals(
      mapOf(
        "old" to "WAL 14",
        "l1" to "WAL 15",
        "p1" to "WAL 16 from WAL 15",
        "p1a" to "WAL 16.1 from WAL 15.1",
        "p1b" to "WAL 16.1.1 from WAL 15.1.1",
      ),
      combine(agreed, laptop, phone).rack.labels(),
    )
  }

  @Test
  fun aChildCutBeforeHearingOfTheNewLabelFollowsToo() {
    val before = agreed.plus("l1", 1000).plus("p1", 1002)
    val told = before.copy(pieces = before.pieces.map { if (it.id == "p1") it.relabel(17) else it })
    val labels = combine(before, told, before.cutOff("p1", "p1a", 1003)).rack.labels()
    assertEquals("WAL 17 from WAL 16", labels["p1"])
    assertEquals("WAL 17.1 from WAL 16.1", labels["p1a"])
  }

  private fun StockPiece.relabel(n: Int) =
    copy(label = PieceLabel("WAL", listOf(n)), relabelFrom = relabelFrom ?: label)

  @Test
  fun twoChildrenOfOneParentAreRenumberedUnderIt() {
    val laptop = agreed.cutOff("old", "x", 20).cutOff("old", "y", 21)
    val phone = agreed.cutOff("old", "a", 30)
    assertEquals(
      mapOf(
        "old" to "WAL 14",
        "a" to "WAL 14.3 from WAL 14.1",
        "x" to "WAL 14.1",
        "y" to "WAL 14.2",
      ),
      combine(agreed, laptop, phone).rack.labels(),
    )
  }

  @Test
  fun equalTimesAreSplitById() {
    val labels = combine(agreed, agreed.plus("z", 5), agreed.plus("b", 5)).rack.labels()
    assertEquals("WAL 15", labels["b"])
    assertEquals("WAL 16 from WAL 15", labels["z"])
  }

  @Test
  fun whatIsPencilledIsRememberedThroughASecondChange() {
    val once = combine(agreed, agreed.plus("l1", 10), agreed.plus("p1", 12)).rack
    val tablet = agreed.plus("t1", 8).plus("t2", 9)
    // t1 takes WAL 15 from l1, and t2 takes WAL 16 from p1, whose board still says WAL 15.
    val labels = combine(agreed, once, tablet).rack.labels()
    assertEquals("WAL 17 from WAL 15", labels["l1"])
    assertEquals("WAL 18 from WAL 15", labels["p1"])
  }

  @Test
  fun aBoardMarkedDoneOnOneDeviceAndRenumberedOnAnotherSaysWhatIsOnItNow() {
    val base = combine(agreed, agreed.plus("l1", 10), agreed.plus("p1", 12)).rack
    val done = base.relabelDone("p1")
    assertNull(done.piece("p1").relabelFrom)
    val moved = base.copy(pieces = base.pieces.map { if (it.id == "p1") it.relabel(18) else it })
    assertEquals("WAL 18 from WAL 16", combine(base, done, moved).rack.labels()["p1"])
  }

  @Test
  fun anOldCopyNeverBringsBackAnEarlierLabelOrMark() {
    val stale = combine(agreed, agreed.plus("l1", 10), agreed.plus("p1", 12)).rack
    val done = stale.relabelDone("p1")
    // With nothing agreed and the old copy saved later, only the labels tell which is newer.
    val result = combine(null, done, stale)
    assertEquals("WAL 16", result.rack.labels()["p1"])
    assertEquals(emptyList(), result.choices, "a label is no choice between two changes")
    assertEquals("WAL 16", combine(null, done, agreed.plus("p1", 12)).rack.labels()["p1"])
  }

  @Test
  fun aRetiredPencilMarkIsNeverHandedOutAgain() {
    val piece = agreed.piece("old").relabel(3)
    val rack = Rack(listOf(piece))
    assertEquals("WAL 15", rack.plus("new", 2).piece("new").label.toString())
  }

  @Test
  fun twoSeparateRacksKeepEveryPiece() {
    val laptop = Rack().plus("l1", 1).plus("l2", 4)
    val phone = Rack().plus("p1", 2).plus("p2", 3)
    val result = combine(null, laptop, phone)
    assertEquals(
      mapOf(
        "l1" to "WAL 1",
        "p2" to "WAL 2",
        "p1" to "WAL 3 from WAL 1",
        "l2" to "WAL 4 from WAL 2",
      ),
      result.rack.labels(),
    )
    assertEquals(2, result.relabelled.size)
  }

  @Test
  fun handEditedParentLoopsStillGetLabels() {
    val loop =
      agreed.plus("x", 2).let { r ->
        r.copy(pieces = r.pieces.map { it.copy(parentId = if (it.id == "x") "old" else "x") })
      }
    assertEquals(2, combine(null, loop, Rack()).rack.pieces.size)
  }
}

/** One piece cut on one device, or on both, while apart. */
class TwoCutsTest : RackCombineBase() {
  private fun Rack.sized(size: PieceSize) = edit("old", size, "", null, "")

  @Test
  fun aPieceCutTwiceKeepsAllLeftoversAndIsFlagged() {
    val a = agreed.cutOff("old", "a", 20, was = 12)
    val b = agreed.cutOff("old", "b", 30, was = 8)
    for (newer in listOf(1L, 9L)) {
      val result = combine(agreed, a, b, aAt = newer)
      val piece = result.rack.piece("old")
      assertEquals(setOf("old", "a", "b"), result.rack.pieces.map { it.id }.toSet())
      assertEquals(listOf(true, false, false), result.rack.pieces.map { it.checkLeftovers })
      // What the later cut left is there, whichever device saved last.
      assertEquals(size(8) to 30L, piece.size to piece.cutAtMillis)
      assertEquals(emptyList(), result.choices, "the flag tells it")
    }
  }

  @Test
  fun aPieceUsedUpOnOneOnlyStaysToBeChecked() {
    val used = agreed.cut("old", RecordedCuts(null), { "x" }, 30)
    val left = agreed.cutOff("old", "b", 20)
    for (rack in listOf(combine(agreed, used, left), combine(agreed, used, left, aAt = 9))) {
      assertNull(rack.rack.piece("old").removed)
      assertTrue(rack.rack.piece("old").checkLeftovers)
    }
    val both = combine(agreed, used, agreed.cut("old", RecordedCuts(null), { "y" }, 20)).rack
    assertEquals(30, both.piece("old").removed?.atMillis)
  }

  @Test
  fun aPieceCutOnOneDeviceIsNotFlagged() {
    val cut = agreed.cutOff("old", "a", 20, was = 12)
    assertEquals(false, combine(agreed, cut, agreed).rack.piece("old").checkLeftovers)
    val edited = agreed.edit("old", size(20), "bin 2", null, "")
    val piece = combine(agreed, cut, edited).rack.piece("old")
    assertEquals(
      Triple("bin 2", size(12), false),
      piece.run { Triple(location, size, checkLeftovers) },
    )
  }

  /** Gone is gone, whatever size the other's cut left: both are known to be since [agreed]. */
  @Test
  fun aPieceTakenOutOnOneAndCutOnTheOtherIsGone() {
    val gone = agreed.remove("old", RemovalReason.DISCARDED, "", 50)
    val rack = combine(agreed, gone, agreed.cutOff("old", "a", 20, was = 12)).rack
    assertEquals(gone.piece("old").removed, rack.piece("old").removed)
    assertNull(rack.piece("a").removed)
  }

  /** A size measured again before the cut was known is not what is left. */
  @Test
  fun theSizeIsWhatTheCutLeftThoughTheEditIsNewer() {
    val cut = agreed.cutOff("old", "a", 20, was = 12)
    val longer = combine(agreed, cut, agreed.sized(size(19)))
    assertEquals(size(12), longer.rack.piece("old").size)
    val choice = longer.choices.single()
    assertEquals(listOf("old", "length"), choice.path)
    assertEquals(combine(agreed, cut, agreed.sized(size(19)), aAt = 9).choices.single(), choice)
    // A dimension that the cut left alone is as it was measured.
    val narrow = size(20).copy(width = Length.inches(3))
    val result = combine(agreed, cut, agreed.sized(narrow))
    assertEquals(size(12).copy(width = Length.inches(3)), result.rack.piece("old").size)
  }

  @Test
  fun aCheckedPieceIsFlaggedAgainOnlyByACutSince() {
    val a = agreed.cutOff("old", "a", 20, was = 12)
    val twice = combine(agreed, a, agreed.cutOff("old", "b", 30, was = 8)).rack
    val checked = twice.leftoversChecked("old")
    assertEquals(false, combine(twice, checked, twice).rack.piece("old").checkLeftovers)
    val cut = twice.cutOff("old", "c", 40, was = 8)
    assertEquals(true, combine(twice, checked, cut).rack.piece("old").checkLeftovers)
    // Also when the cut left nothing but the piece itself.
    val shorter = twice.cut("old", RecordedCuts(size(4)), { "x" }, 40)
    assertEquals(true, combine(twice, checked, shorter).rack.piece("old").checkLeftovers)
  }

  /**
   * The phone's own cut is in its base, so only the remote copy's warning tells of the laptop's.
   */
  @Test
  fun aWarningStaysThoughThePieceIsCutAgainBeforeItIsSeen() {
    val phone = agreed.cutOff("old", "a", 30, was = 12)
    val flagged = combine(agreed, phone, agreed.cutOff("old", "b", 20, was = 15)).rack
    val again = phone.cutOff("old", "c", 40, was = 8)
    for (newer in listOf(1L, 9L)) {
      val piece = combine(phone, again, flagged, aAt = newer).rack.piece("old")
      assertEquals(
        Triple(40L, true, size(8)),
        piece.run { Triple(cutAtMillis, checkLeftovers, size) },
      )
    }
  }

  /** What the third device's cut left came too late for the owner to have seen it. */
  @Test
  fun checkedBeforeAnotherCutWasKnownIsFlaggedAgain() {
    val twice = combine(agreed, agreed.cutOff("old", "a", 20), agreed.cutOff("old", "b", 30)).rack
    val third = combine(agreed, twice, agreed.cutOff("old", "c", 25)).rack
    val checked = twice.leftoversChecked("old")
    for (newer in listOf(1L, 9L)) {
      assertTrue(combine(twice, checked, third, aAt = newer).rack.piece("old").checkLeftovers)
    }
  }

  /**
   * The phone cut it again without knowing of the laptop's cut, which another device has checked.
   */
  @Test
  fun cutAgainBeforeAnotherCutWasKnownIsFlaggedThoughThatWasChecked() {
    val phone = agreed.cutOff("old", "b", 30)
    val twice = combine(agreed, agreed.cutOff("old", "a", 20), phone).rack
    val checked = twice.leftoversChecked("old")
    val again = phone.cutOff("old", "c", 40)
    for (newer in listOf(1L, 9L)) {
      assertTrue(combine(phone, again, checked, aAt = newer).rack.piece("old").checkLeftovers)
    }
  }

  /** Both clocks are behind the last cut, so each gives its own the next time after that. */
  @Test
  fun twoCutsWithOneTimeAreStillTwo() {
    val ahead = agreed.cutOff("old", "x", 99)
    val a = ahead.cutOff("old", "a", 20, was = 12)
    val b = ahead.cutOff("old", "b", 30, was = 8)
    assertEquals(a.piece("old").cutAtMillis, b.piece("old").cutAtMillis)
    assertTrue(combine(ahead, a, b).rack.piece("old").checkLeftovers)
    val used = ahead.cut("old", RecordedCuts(null, listOf(size(5))), { "u" }, 30)
    val piece = combine(ahead, a, used).rack.piece("old")
    assertEquals(null to true, piece.removed to piece.checkLeftovers)
  }
}

/** What the two sides tell of a cut that one of them may have known of. */
class KnownCutsTest : RackCombineBase() {
  private val sent = agreed.cutOff("old", "a", 20, was = 12)
  private val onlySize = RecordedCuts(size(4))

  private fun flagged(base: Rack?, a: Rack, b: Rack): Boolean =
    listOf(1L, 9L)
      .map { combine(base, a, b, aAt = it).rack.piece("old").checkLeftovers }
      .distinct()
      .single()

  /** Sent, but the answer was lost, so this device still takes the rack before it as agreed. */
  @Test
  fun aPieceAddedSinceWhatIsAgreedIsNotFlaggedWhenItIsUsedUp() {
    val added = agreed.plus("new", 5)
    val gone = added.remove("new", RemovalReason.USED, "", 50)
    val piece = combine(agreed, gone, added, aAt = 9).rack.piece("new")
    assertEquals(50L to false, piece.removed?.atMillis to piece.checkLeftovers)
    // A cut still has the last word, whichever side was saved later.
    val cut = added.cut("new", RecordedCuts(null), { "x" }, 50)
    for (newer in listOf(1L, 9L)) {
      val used = combine(agreed, cut, added, aAt = newer).rack.piece("new")
      assertEquals(50L to false, used.removed?.atMillis to used.checkLeftovers)
    }
  }

  /** As after a lost answer, or when an old copy is joined. */
  @Test
  fun aSideThatKnewOfBothCutsIsNotFlagged() {
    val again = sent.cutOff("old", "c", 40, was = 8)
    val usedUp = sent.cut("old", RecordedCuts(null), { "x" }, 40)
    for (base in listOf(agreed, null)) {
      assertEquals(false, flagged(base, again, sent))
      assertEquals(size(8), combine(base, again, sent).rack.piece("old").size)
      assertEquals(false, flagged(base, usedUp, sent))
      assertEquals(40L, combine(base, usedUp, sent).rack.piece("old").removed?.atMillis)
    }
  }

  /**
   * A cut that used the piece up arrived, but not its answer. The other device had the piece back,
   * and cut it again or not.
   */
  @Test
  fun aPiecePutBackAfterALostAnswerStays() {
    val usedUp = agreed.cut("old", RecordedCuts(null, listOf(size(5))), { "a" }, 20)
    val back = usedUp.restore("old")
    // The piece may have been out of the shop before all that.
    val out = agreed.remove("old", RemovalReason.DISCARDED, "", 5)
    for (there in listOf(back, back.cutOff("old", "c", 40, was = 8))) {
      for (base in listOf(agreed, out)) {
        for (newer in listOf(1L, 9L)) {
          val result = combine(base, usedUp, there, aAt = newer)
          assertEquals(there.piece("old"), result.rack.piece("old"))
          val told = result.choices.filter { it.path.last() == "removed" }
          assertEquals(if (base == out) listOf(JsonNull) else emptyList(), told.map { it.kept })
        }
      }
    }
  }

  /** The other way round, the piece is put back first and used up by who had heard of it. */
  @Test
  fun aPieceUsedUpAfterALostAnswerIsGone() {
    val out = agreed.remove("old", RemovalReason.DISCARDED, "", 5)
    val back = out.restore("old").cutOff("old", "a", 20, was = 12)
    val usedUp = back.cut("old", RecordedCuts(null), { "x" }, 40)
    for (newer in listOf(1L, 9L)) {
      val piece = combine(out, back, usedUp, aAt = newer).rack.piece("old")
      assertEquals(40L to false, piece.removed?.atMillis to piece.checkLeftovers)
    }
  }

  /** Who cut it again had not heard that it was taken away since. */
  @Test
  fun aPieceTakenAwayAfterALostAnswerAndCutAgainIsToBeChecked() {
    val gone = sent.remove("old", RemovalReason.DISCARDED, "", 30)
    val again = sent.cutOff("old", "c", 40, was = 8)
    for (newer in listOf(1L, 9L)) {
      val piece = combine(agreed, gone, again, aAt = newer).rack.piece("old")
      assertEquals(null to true, piece.removed to piece.checkLeftovers)
    }
  }

  /** Nothing but its time tells of a cut that left only the piece itself. */
  @Test
  fun aCutThatLeftNoOtherPieceIsNotTakenAsKnown() {
    for (base in listOf(agreed, null)) {
      val quiet = agreed.cut("old", onlySize, { "x" }, 20)
      assertEquals(true, flagged(base, quiet, agreed.cutOff("old", "c", 40)))
      val quietAgain = sent.cut("old", onlySize, { "x" }, 30)
      assertEquals(true, flagged(base, quietAgain, sent.cutOff("old", "c", 40, was = 8)))
    }
  }
}

/** A copy of the rack from before a cut, joined when nothing is agreed. */
class OldCopyTest : RackCombineBase() {
  private val usedUp = agreed.cut("old", RecordedCuts(null), { "x" }, 20)

  private fun old(a: Rack, b: Rack, aAt: Long) = combine(null, a, b, aAt)

  @Test
  fun aPieceUsedUpStaysUsedUp() {
    for (newer in listOf(1L, 9L)) {
      val result = old(agreed, usedUp, newer)
      assertEquals(usedUp.piece("old"), result.rack.piece("old"))
      val choice = result.choices.single()
      assertEquals(listOf("old", "removed"), choice.path)
      assertEquals(JsonNull, choice.dropped)
    }
  }

  @Test
  fun aPieceCutShorterStaysShorter() {
    val cut = agreed.cutOff("old", "a", 20, was = 12)
    for (newer in listOf(1L, 9L)) {
      val result = old(agreed, cut, newer)
      assertEquals(cut.piece("old"), result.rack.piece("old"))
      assertEquals(JsonPrimitive(size(12).length.nanometres), result.choices.single().kept)
    }
  }

  /** Apps before boards gave a cut no time, and a piece taken out by hand has none either. */
  @Test
  fun aPieceUsedUpWithNoTimeToTellIsFlagged() {
    val gone = agreed.remove("old", RemovalReason.USED, "", 50)
    for (other in listOf(agreed, agreed.cutOff("old", "a", 20, was = 12))) {
      for (newer in listOf(1L, 9L)) {
        val result = old(other, gone, newer)
        val piece = result.rack.piece("old")
        assertNull(piece.removed)
        assertTrue(piece.checkLeftovers)
        assertEquals(other.piece("old").size, piece.size)
        assertEquals(emptyList(), result.choices, "the flag tells it")
      }
    }
    val both = old(gone, agreed.remove("old", RemovalReason.USED, "", 60), 1).rack.piece("old")
    assertEquals(60L to false, both.removed?.atMillis to both.checkLeftovers)
  }

  /** What an older app's cut left tells of it, though it has no time. */
  @Test
  fun aPieceCutShorterWithNoTimeToTellIsFlagged() {
    val cut = agreed.cutOff("old", "a", 20, was = 12)
    val older = cut.copy(pieces = cut.pieces.map { it.copy(cutAtMillis = null) })
    for (newer in listOf(1L, 9L)) {
      assertTrue(old(agreed, older, newer).rack.piece("old").checkLeftovers)
      // The other side's own cut is known, and then there were two.
      val two = old(agreed.cutOff("old", "b", 30), older, newer).rack.piece("old")
      assertEquals(30L to true, two.cutAtMillis to two.checkLeftovers)
    }
  }

  /** It was decided, not cut, so the later change counts and is told as any other. */
  @Test
  fun aPieceDiscardedFollowsTheLaterChange() {
    val gone = agreed.remove("old", RemovalReason.DISCARDED, "", 50)
    assertEquals(gone.pieces, old(agreed, gone, 1).rack.pieces)
    assertEquals(agreed.pieces, old(agreed, gone, 9).rack.pieces)
  }

  @Test
  fun aWarningIsKeptWhenNothingIsAgreed() {
    val one = agreed.cutOff("old", "a", 20, was = 12)
    val flagged = combine(agreed, one, agreed.cutOff("old", "b", 30, was = 8)).rack
    val checked = flagged.leftoversChecked("old")
    for (newer in listOf(1L, 9L)) {
      assertTrue(old(flagged, checked, newer).rack.piece("old").checkLeftovers)
    }
  }
}

/** What becomes of the pieces' other fields, and of the custom woods' codes. */
class RackFieldCombineTest : RackCombineBase() {
  @Test
  fun aPieceMissingOnOneSideStays() {
    val result = combine(agreed, Rack(), agreed)
    assertEquals(agreed.pieces, result.rack.pieces)
    // Started again after an unreadable file, with a new first board.
    val fresh = combine(agreed, Rack().plus("new", 99), agreed).rack
    assertEquals(setOf("old", "new"), fresh.pieces.map { it.id }.toSet())
  }

  @Test
  fun removedOnOneAndEditedOnTheOtherKeepsBoth() {
    val removed = agreed.remove("old", RemovalReason.USED, "", 50)
    val edited = agreed.edit("old", size(20), "bin 2", 900, "")
    val result = combine(agreed, removed, edited)
    val piece = result.rack.piece("old")
    assertEquals("bin 2", piece.location)
    assertEquals(RemovalReason.USED, piece.removed?.reason)
    assertTrue(result.choices.isEmpty())
  }

  @Test
  fun aRestoredPieceIsRestoredEverywhere() {
    val removed = agreed.remove("old", RemovalReason.USED, "", 50)
    assertNull(combine(removed, removed.restore("old"), removed).rack.piece("old").removed)
  }

  @Test
  fun theNewerOfTwoChangesToOneFieldWins() {
    val a = agreed.edit("old", size(20), "bin 1", null, "")
    val b = agreed.edit("old", size(20), "bin 2", null, "")
    val result = combine(agreed, a, b)
    assertEquals("bin 2", result.rack.piece("old").location)
    assertEquals(listOf(listOf("old", "location")), result.choices.map { it.path })
    assertEquals("bin 1", combine(agreed, a, b, aAt = 9).rack.piece("old").location)
  }

  private fun custom(wood: String, code: String, id: String, at: Long) =
    Rack().withCustomCode(wood, code).plus(id, at, wood)

  @Test
  fun aCodeOnTwoWoodsStaysOnTheOneWithTheOlderPiece() {
    val result = combine(null, custom("olive", "OLIV", "a", 9), custom("oliver", "OLIV", "b", 5))
    assertEquals(mapOf("olive" to "OLIA", "oliver" to "OLIV"), result.rack.codes)
    assertEquals(mapOf("a" to "OLIA 1 from OLIV 1", "b" to "OLIV 1"), result.rack.labels())
  }

  @Test
  fun aNewCodeIsOneNoBoardHasCarried() {
    val taken = custom("oleander", "OLIA", "c", 1)
    val a = taken.withCustomCode("olive", "OLIV").plus("a", 9, "olive")
    val result = combine(null, a, custom("oliver", "OLIV", "b", 5))
    assertEquals("OLIB", result.rack.codes["olive"])
  }

  /** A rack whose one board of `olive` has [now], and still says [mark]. */
  private fun marked(now: String, mark: String): Rack {
    val rack = custom("olive", now, "o", 1)
    val from = PieceLabel(mark, listOf(7))
    return rack.copy(pieces = rack.pieces.map { it.copy(relabelFrom = from) })
  }

  @Test
  fun aLabelStillPencilledOnAnotherWoodIsNotGivenOut() {
    val base = marked("OLIA", "OLIV").withCustomCode("oliver", "OLIV")
    fun with(id: String, at: Long) =
      base.copy(
        pieces = base.pieces + custom("oliver", "OLIV", id, at).pieces,
      )
    val labels = combine(base, with("a", 5), with("b", 6)).rack.labels()
    assertEquals("OLIV 1", labels["a"])
    assertEquals("OLIV 8 from OLIV 1", labels["b"])
  }

  @Test
  fun aCodeStillPencilledOnABoardIsNotGivenOut() {
    val a = marked("OLIX", "OLIA").withCustomCode("olive2", "OLIV").plus("a", 9, "olive2")
    val result = combine(null, a, custom("oliver", "OLIV", "b", 5))
    assertEquals("OLIB", result.rack.codes["olive2"])
  }

  @Test
  fun aWoodWithTwoCodesKeepsTheOlder() {
    val result = combine(null, custom("olive", "OL", "a", 9), custom("olive", "OLIV", "b", 5))
    assertEquals(mapOf("olive" to "OLIV"), result.rack.codes)
    assertEquals(mapOf("a" to "OLIV 2 from OL 1", "b" to "OLIV 1"), result.rack.labels())
  }

  @Test
  fun aCodeNobodyUsedGivesWay() {
    val unused = Rack().withCustomCode("ash2", "OLIV")
    val result = combine(null, unused, custom("olive", "OLIV", "a", 9))
    assertEquals(mapOf("ash2" to "OLIA", "olive" to "OLIV"), result.rack.codes)
    assertTrue(result.relabelled.isEmpty())
  }
}
