package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.guide.cuttingSteps
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Recording what came out of a claimed piece, and planning the rest again. */
class RecordCutsTest : BuildTestBase() {
  private val started = rackW.started(first, "1")
  private val walnut = walnutOf(first).map { it.id }

  @Test
  fun recordCuts() {
    val rack = started.cut14("1")
    assertEquals(end14, rack.piece("wal14").size)
    assertEquals(20, rack.piece("wal14").cutAtMillis)
    val offcut = rack.pieces.last()
    assertEquals("WAL 14.1", offcut.label.toString())
    assertEquals(edge14, offcut.size)
    assertEquals("wal14", offcut.parentId)
    assertNull(offcut.cutAtMillis)
    assertFalse(rack.piece("wal14").checkLeftovers)
    val before = started.build("1").pieces.getValue("wal14")
    val cut = rack.build("1").cuts.single()
    val sawn = walnutOf(first).drop(1)
    assertEquals(
      BuildCut(cut.id, "wal14", PlanExamples.wal14.size, before.sections, sawn, 10, 20),
      cut,
    )
    assertTrue(rack.pieces.none { it.id == cut.id })
    assertEquals(setOf("wal9"), rack.build("1").pieces.keys)
    assertEquals(started.build("1").missing(), rack.build("1").missing())
    assertEquals(listOf("WAL 14", "WAL 14.1"), rack.unclaimed().map { "${it.label}" })
  }

  @Test
  fun aPieceUsedUpIsGoneAndItsStripsStay() {
    val rack = started.recordCuts("1", "wal14", RecordedCuts(null, listOf(edge14)), ::newId, 20)
    assertEquals(Removal(20, RemovalReason.USED), rack.piece("wal14").removed)
    assertEquals(20, rack.piece("wal14").cutAtMillis)
    assertEquals(started.build("1").missing(), rack.build("1").missing())
    val plan = rack.planOf(rack.build("1"))
    assertEquals(listOf(false, true), plan.pieces.map { it.cut })
    // Putting it back in the rack doesn't make it claimed.
    assertEquals(setOf("wal9"), rack.restore("wal14").claims().keys)
    assertEquals(rack.builds, rack.restore("wal14").builds)
  }

  @Test
  fun aSpoiledStripIsNeededAgain() {
    val spoiled = walnut[1]
    val build = started.cut14("1", setOf(spoiled)).build("1")
    assertEquals(walnut.drop(2), build.cutFrom("wal14"))
    assertEquals(setOf(spoiled), build.cuts.single().spoiled)
    assertEquals(listOf(spoiled), build.missing().walnut().map { it.id })
  }

  /** A spoiled strip was sawn too, so it is no offcut: the cut shows what really came out. */
  @Test
  fun aCutIsShownAsItWasMade() {
    val rack = started.cut14("1", setOf(walnut[1]))
    val before = started.build("1").pieces.getValue("wal14").sections
    val shown = rack.planOf(rack.build("1")).pieces.single { it.cut }
    assertEquals(before, shown.sections)
    assertEquals(Leftovers(end14, listOf(edge14)), leftovers(shown.piece.size, before, profile))
    assertEquals(walnut.drop(2), shown.gives.map { it.stripId })
    // So it is after the board no longer wants any strip of that size.
    val none = rack.changeStrips("1", stripsFor(first).filter { it.id !in walnut })
    assertEquals(rack.build("1").cuts, none.build("1").cuts)
    val spare = none.planOf(none.build("1")).pieces.single { it.cut }
    assertEquals(before, spare.sections)
    assertEquals(walnutOf(first).drop(1), spare.strips)
    assertEquals(emptyList(), spare.gives)
  }

  @Test
  fun spoilingEveryStripStillCutsThePiece() {
    val rack = started.cut14("1", walnut.drop(1).toSet())
    val build = rack.build("1")
    assertEquals(end14, rack.piece("wal14").size)
    assertEquals("WAL 14.1", rack.pieces.last().label.toString())
    assertEquals(walnut.drop(1).toSet(), build.cuts.single().spoiled)
    assertEquals(emptyList(), build.cutFrom("wal14"))
    assertEquals(walnut.drop(1), build.missing().walnut().map { it.id })
    assertEquals(setOf("wal9"), rack.claims().keys)
    assertEquals(emptyList(), rack.planOf(build).pieces.single { it.cut }.gives)
  }

  @Test
  fun whatCannotBeRecordedIsRefused() {
    // The large strip is in WAL 9.
    refused { started.cut14("1", setOf(walnut[0])) }
    refused { started.cut14("2") }
    refused { started.cut14("1").cut14("1") }
    refused { started.release("1", "wal14", LostReason.RELEASED).cut14("1") }
    refused { started.recordCuts("1", "wal20", RecordedCuts(null), ::newId, 20) }
    val longer = end14.copy(length = inch(51))
    refused { started.recordCuts("1", "wal14", RecordedCuts(longer), ::newId, 20) }
    // It is refused before an id is taken for a leftover.
    val none = { error("an id was taken") }
    refused { started.recordCuts("1", "wal14", RecordedCuts(end14, listOf(longer)), none, 20) }
  }

  /** The commonest case: a strip is spoiled, and the rest of the same board gives another. */
  @Test
  fun theBoardThatCutAPieceClaimsItsEndForASpoiledStrip() {
    val spoiled = walnut[1]
    val cut = started.cut14("1", setOf(spoiled))
    // The edge offcut is too narrow for a strip, so only the end can give it.
    val plan = planLumber(cut.build("1").missing(), cut.unclaimed(), profile)
    assertEquals(listOf("WAL 14"), plan.labels())
    val claimed = cut.claim("1", plan, 30)
    assertEquals(mapOf("wal9" to "1", "wal14" to "1"), claimed.claims().ids())
    assertEquals(cut.build("1").cuts, claimed.build("1").cuts)
    assertEquals(emptyList(), claimed.build("1").missing().walnut())
    // The cut is shown from the whole board, and the claim from what is left of it.
    val shown = claimed.planOf(claimed.build("1")).pieces.filter { it.piece.id == "wal14" }
    assertEquals(
      listOf(PlanExamples.wal14.size to true, end14 to false),
      shown.map { it.piece.size to it.cut },
    )
    assertEquals(listOf(2, 1), shown.map { it.gives.size })

    val rest = end14.copy(length = inch(3, 3, 4))
    val done = claimed.recordCuts("1", "wal14", RecordedCuts(rest), ::newId, 40)
    val build = done.build("1")
    assertEquals(listOf(PlanExamples.wal14.size, end14), build.cuts.map { it.from })
    assertEquals(listOf(20L, 40L), build.cuts.map { it.cutAtMillis })
    assertEquals(listOf(10L, 30L), build.cuts.map { it.claimedAtMillis })
    assertEquals(2, build.cuts.map { it.id }.toSet().size)
    assertEquals(walnut.drop(1), build.cutFrom("wal14"))
    assertEquals(setOf("wal9"), build.pieces.keys)
    assertEquals(emptyList(), build.missing().walnut())
    assertEquals(rest, done.piece("wal14").size)
    assertEquals(listOf(false, true, true), done.planOf(build).pieces.map { it.cut })
  }

  /** The offcuts that the steps of the board's claim on `WAL 14` say to label, in their order. */
  private fun Rack.pencilled(): List<Pair<String, PieceSize>> {
    val plan = planOf(build("1"))
    val claim = plan.pieces.single { it.piece.id == "wal14" && !it.cut }
    val left = leftoversOf(claim, profile)
    val offcuts = left.edges.zip(left.sizes.edges).filter { it.first != null }
    val labels = offcuts.map { "${it.first}" }
    assertEquals(labels, namedOnOffcuts(claim, plan))
    return labels.zip(offcuts.map { it.second!! })
  }

  private fun Rack.namedOnOffcuts(planned: PlannedPiece, plan: LumberPlan): List<String> =
    cuttingSteps(planned, plan.strips, leftoversOf(planned, profile), profile, Examples.fmt)
      .filter { it.text.startsWith("Pencil WAL") }
      .flatMap { step -> Regex("WAL [0-9.]*[0-9]").findAll(step.text).map { it.value } }

  /** Records the cut that the steps are for; what it adds to the rack has the labels they name. */
  private fun Rack.cutByTheSteps(spoiled: Set<Int>, at: Long): Rack {
    val offcuts = pencilled()
    val claim = build("1").pieces.getValue("wal14")
    val end = leftovers(piece("wal14").size, claim.sections, profile).end
    val cuts = RecordedCuts(end, offcuts.map { it.second }, spoiled)
    val rack = recordCuts("1", "wal14", cuts, ::newId, at)
    val added = rack.pieces.filter { new -> pieces.none { it.id == new.id } }
    assertEquals(offcuts, added.map { "${it.label}" to it.size })
    return rack
  }

  @Test
  fun theStepsNameTheLabelsThatRecordingTheCutGives() {
    val before = started.pencilled()
    assertEquals(listOf("WAL 14.1" to edge14), before)

    val once = started.cutByTheSteps(setOf(walnut[1]), 20)
    val plan = planLumber(once.build("1").missing(), once.unclaimed(), profile)
    val again = once.claim("1", plan, 30)
    assertEquals(listOf("WAL 14.2"), again.pencilled().map { it.first })

    val twice = again.cutByTheSteps(emptySet(), 40)
    assertEquals(
      listOf("WAL 14", "WAL 14.1", "WAL 14.2"),
      twice.pieces.filter { it.id != "wal9" }.map { "${it.label}" },
    )
  }

  /** Its offcuts have their labels by now, and the next ones are for another cut. */
  @Test
  fun aRecordedCutHandsOutNoLabels() {
    val rack = started.cut14("1")
    val plan = rack.planOf(rack.build("1"))
    val cut = plan.pieces.single { it.cut }
    val left = LabelledLeftovers(Leftovers(end14, listOf(edge14)), cut.piece.label, listOf(null))
    assertEquals(left, rack.leftoversOf(cut, profile))
    assertEquals(emptyList(), rack.namedOnOffcuts(cut, plan))
    val steps = cuttingSteps(cut, plan.strips, left, profile, Examples.fmt).map { it.text }
    assertEquals(emptyList(), steps.filter { it.startsWith("Check that") })
    // By then the end may carry another label, but a cut still to make has it checked.
    val claim = started.planOf(started.build("1")).pieces.single { it.piece.id == "wal14" }
    val toMake = cuttingSteps(claim, plan.strips, left, profile, Examples.fmt).map { it.text }
    assertEquals(1, toMake.count { it.startsWith("Check that WAL 14") })
  }

  @Test
  fun planAgainTakesTheEndOfAPieceTheBoardHasCut() {
    val cut = started.cut14("1", setOf(walnut[1]))
    val build = cut.again(cut.build("1").strips)
    assertEquals(cut.build("1").cuts, build.cuts)
    // Both strips it still needs fit there, which uses less wood than WAL 9 for one of them.
    assertEquals(listOf(walnut[0], walnut[1]), build.stripsIn("wal14"))
    assertEquals(LostReason.RELEASED, build.pieces["wal9"]?.lost)
    assertEquals(emptyList(), build.missing().walnut())
  }

  private fun Rack.again(strips: List<StripNeed>, shop: ShopProfile = profile): BoardBuild =
    planAgain("1", strips, shop, 30).build("1")

  @Test
  fun planAgainKeepsMatchingCutStrips() {
    val cut = started.cut14("1")
    val renumbered = stripsFor(first).map { it.copy(id = 500 - it.id) }
    val build = cut.again(renumbered)
    assertEquals(stripsFor(first), build.strips)
    assertEquals(cut.build("1").cuts, build.cuts)
    // The uncut piece was let go and claimed again.
    assertEquals(
      cut.build("1").pieces.getValue("wal9").copy(claimedAtMillis = 30),
      build.pieces["wal9"],
    )
    assertEquals(10, build.startedAtMillis)
  }

  private fun List<StripNeed>.change(id: Int, f: (StripNeed) -> StripNeed) = map {
    if (it.id == id) f(it) else it
  }

  @Test
  fun planAgainDropsACutStripOfAnotherWidth() {
    val cut = started.cut14("1")
    val wider = stripsFor(first).change(walnut[2]) { it.copy(width = it.width + Length(1)) }
    val build = cut.again(wider)
    // Strips alike but for the id are one as good as another.
    assertEquals(walnut.slice(1..2), build.cutFrom("wal14"))
    val added = stripsFor(first).maxOf { it.id } + 1
    assertEquals(added, build.strips[wider.indexOfFirst { it.id == walnut[2] }].id)
    // It is to come from the end of the same piece, with the one that was still to cut.
    assertEquals(listOf(walnut[0], added), build.stripsIn("wal14"))
    assertEquals(cut.build("1").cuts, build.cuts)
    // The record of a piece still names that number, so another strip gets a higher one.
    val narrower = stripsFor(first).change(walnut[2]) { it.copy(width = it.width - Length(1)) }
    val third = started.again(wider)
    val fourth = Rack(started.pieces, builds = listOf(third)).again(narrower)
    assertEquals(added + 1, fourth.strips.maxOf { it.id })
  }

  /** As in a damaged file: the cut names a strip that the board doesn't list. */
  @Test
  fun aNewStripIsNotTakenForOneThatOnlyACutNames() {
    val next = stripsFor(first).maxOf { it.id } + 1
    val strange = PlanSection(inch(5), listOf(PlacedStrip(next, inch(1), inch(1))))
    val odd =
      started
        .build("1")
        .copy(cuts = listOf(BuildCut("x", "wal20", end14, listOf(strange), emptyList(), 4, 5)))
    val wider = stripsFor(first).change(walnut[2]) { it.copy(width = it.width + Length(1)) }
    val build = started.copy(builds = listOf(odd)).again(wider)
    assertEquals(emptyList(), build.cutFrom("wal20"))
    assertEquals(next + 1, build.strips.maxOf { it.id })
    // So it is when only its list of strips has it.
    val listed = stripsFor(first).first().copy(id = next + 7)
    val other = odd.copy(cuts = odd.cuts.map { it.copy(strips = listOf(listed)) })
    val again = started.copy(builds = listOf(other)).again(wider)
    assertEquals(next + 8, again.strips.maxOf { it.id })
  }

  /** A cut names its strips for good, so their numbers, and letters, are never given out again. */
  @Test
  fun aNewStripIsNotTakenForOneThatIsNotWanted() {
    val highest = stripsFor(first).maxOf { it.id } + 1
    // The large strip comes last, so that it has the highest number, and is cut from WAL 9.
    val last = stripsFor(first).change(walnut[0]) { it.copy(id = highest) }
    val plan = planLumber(last, rackW.unclaimed(), profile)
    val cut =
      rackW.start("1", first, plan, 10).recordCuts("1", "wal9", RecordedCuts(null), ::newId, 20)
    assertEquals(listOf(highest), cut.build("1").cutFrom("wal9"))
    val without = cut.planAgain("1", last.filter { it.id != highest }, profile, 30)
    assertEquals(emptyList(), without.build("1").cutFrom("wal9"))
    val wider = last.change(highest) { it.copy(width = it.width + Length(1)) }
    val build = without.again(wider)
    assertEquals(highest + 1, build.strips.maxOf { it.id })
    assertEquals(emptyList(), build.cutFrom("wal9"))
  }

  @Test
  fun aSpoiledStripThatIsNowhereInTheCutIsIgnored() {
    val cut = started.cut14("1")
    val build = cut.build("1")
    val odd = build.copy(cuts = build.cuts.map { it.copy(spoiled = setOf(walnut[0], 999)) })
    assertEquals(build.cutFrom("wal14"), odd.cutFrom("wal14"))
    assertEquals(build.missing(), odd.missing())
    val rack = cut.copy(builds = listOf(odd))
    assertEquals(walnut.drop(1), rack.again(stripsFor(first)).cutFrom("wal14"))
  }

  /** The same design a little narrower, as a change that the owner takes back. */
  private val narrower = stripsFor(first).map { it.copy(width = it.width - Length(1)) }

  /** Three good strips stay on the bench, whatever the design was in between. */
  @Test
  fun changingBackHasTheCutStripsAgain() {
    val cut = started.cut14("1")
    val changed = cut.planAgain("1", narrower, profile, 30)
    assertEquals(emptyList(), changed.build("1").cutFrom("wal14"))
    assertEquals(cut.build("1").cuts, changed.build("1").cuts)
    val back = changed.planAgain("1", stripsFor(first), profile, 40)
    assertEquals(walnut.drop(1), back.build("1").cutFrom("wal14"))
    assertEquals(walnut.drop(1), back.build("1").strips.walnut().drop(1).map { it.id })
    assertEquals(mapOf("wal9" to "1"), back.claims().ids())
    assertEquals(emptyList(), back.build("1").missing().walnut())
  }

  @Test
  fun changingBackDoesNotHaveTheSpoiledStrip() {
    val cut = started.cut14("1", setOf(walnut[2]))
    val changed = cut.planAgain("1", narrower, profile, 30)
    val build = changed.changeStrips("1", stripsFor(first)).build("1")
    assertEquals(listOf(walnut[1], walnut[3]), build.cutFrom("wal14"))
    val missing = build.missing().walnut()
    assertEquals(2, missing.size)
    // It is a new strip, so nothing takes it for the one that was spoiled.
    assertTrue(missing.all { it.id > stripsFor(first).maxOf { old -> old.id } })
    assertEquals(setOf(walnut[2]), build.cuts.single().spoiled)
  }

  @Test
  fun aChangedDesignTakesAsManyCutStripsAsItWants() {
    val changed = started.cut14("1").planAgain("1", narrower, profile, 30)
    val two = stripsFor(first).filter { it.id != walnut[1] }
    val rack = changed.planAgain("1", two, profile, 40)
    val build = rack.build("1")
    assertEquals(walnut.slice(1..2), build.cutFrom("wal14"))
    assertEquals(mapOf("wal9" to "1"), rack.claims().ids())
    // The third is a good strip that the board has no use for, not one that it still needs.
    assertEquals(emptyList(), build.missing().walnut())
    assertEquals(walnut.drop(1), changed.again(stripsFor(first)).cutFrom("wal14"))
  }

  /** Only combining two devices can leave it so. */
  @Test
  fun aStripInTwoCutsIsHeldByTheEarlierOne() {
    val build = started.cut14("1").build("1")
    val cut = build.cuts.single().copy(id = "m")
    fun heldBy(other: BuildCut): List<String> =
      listOf(listOf(cut, other), listOf(other, cut)).map { cuts ->
        val both = build.copy(cuts = cuts)
        assertEquals(build.missing(), both.missing())
        cuts
          .single { both.held(it) == walnut.drop(1).toSet() }
          .id
          .also {
            assertEquals(3, cuts.sumOf { both.held(it).size })
          }
      }
    assertEquals(listOf("z", "z"), heldBy(cut.copy(id = "z", cutAtMillis = 19)))
    assertEquals(listOf("m", "m"), heldBy(cut.copy(id = "a", cutAtMillis = 21)))
    assertEquals(listOf("a", "a"), heldBy(cut.copy(id = "a")))
    // One that was spoiled in the earlier cut is held by the other.
    val earlier = cut.copy(id = "a", cutAtMillis = 5, spoiled = walnut.toSet())
    assertEquals(listOf("m", "m"), heldBy(earlier))
  }

  /** Two devices that plan again while apart can each give a new strip the same number. */
  @Test
  fun anotherStripWithTheNumberOfACutOneGetsItsOwn() {
    val cut = started.cut14("1")
    val short =
      stripsFor(first)
        .change(walnut[1]) { it.copy(length = inch(20)) }
        .filter { it.id !in walnut.drop(2) }
    val clash = cut.build("1").copy(strips = short)
    val build = cut.copy(builds = listOf(clash)).changeStrips("1", short).build("1")
    assertEquals(emptyList(), build.cutFrom("wal14"))
    assertEquals(listOf(inch(23), inch(20)), build.missing().walnut().map { it.length })
  }

  @Test
  fun changingTheStripsReleasesEveryClaimAndNothingElse() {
    val cut = started.cut14("1", setOf(walnut[1]))
    val rack = cut.changeStrips("1", stripsFor(first))
    assertEquals(emptyMap(), rack.claims())
    assertEquals(LostReason.RELEASED, rack.build("1").pieces.getValue("wal9").lost)
    assertEquals(cut.pieces, rack.pieces)
    // Strips alike may change places, but the same ones are cut and the same ones are not.
    assertEquals(stripsFor(first).toSet(), rack.build("1").strips.toSet())
    assertEquals(walnut.drop(2), rack.build("1").cutFrom("wal14"))
    assertEquals(walnut.take(2), rack.build("1").missing().walnut().map { it.id })
    // Why a claim was lost before is not told differently now.
    val lost = cut.release("1", "wal9", LostReason.CHANGED).changeStrips("1", stripsFor(first))
    assertEquals(LostReason.CHANGED, lost.build("1").pieces.getValue("wal9").lost)
  }

  /** The plan is made on a copy of the rack, which can change before both are saved. */
  @Test
  fun aPlanMadeMeanwhileIsRefusedWhenTheRackHasChanged() {
    val copy = started.changeStrips("1", stripsFor(first))
    val plan = planLumber(copy.build("1").missing(), copy.unclaimed(), profile)
    val saved = started.changeStrips("1", stripsFor(first)).claim("1", plan, 30)
    assertEquals(setOf("wal9", "wal14"), saved.claims().keys)
    // Its strips were cut in the meantime.
    refused { started.cut14("1").changeStrips("1", stripsFor(first)).claim("1", plan, 30) }
    val gone = started.release("1", "wal9", LostReason.REMOVED)
    val removed = gone.remove("wal9", RemovalReason.DISCARDED, "", 20)
    refused { removed.changeStrips("1", stripsFor(first)).claim("1", plan, 30) }
  }

  @Test
  fun aCutStripOfAnotherLengthIsNotKept() {
    val shorter = stripsFor(first).change(walnut[2]) { it.copy(length = inch(22)) }
    val build = started.cut14("1").again(shorter)
    assertEquals(walnut.slice(1..2), build.cutFrom("wal14"))
    val planned = build.stripsIn("wal14").toSet()
    assertEquals(
      listOf(inch(23), inch(22)),
      build.strips.filter { it.id in planned }.map { it.length },
    )
  }

  @Test
  fun aCutStripStillServesInAPanelOfAnotherName() {
    val cut = started.cut14("1")
    val renamed = stripsFor(first).map { it.copy(panelNames = listOf("Z")) }
    val build = cut.again(renamed)
    assertEquals(walnut.drop(1), build.cutFrom("wal14"))
    assertEquals(listOf("Z"), build.strips.flatMap { it.panelNames }.distinct())
  }

  @Test
  fun aStripStillToCutIsNotTakenForACutOne() {
    val cut = started.cut14("1", setOf(walnut[1]))
    // One small strip fewer: the two already cut are the ones kept.
    val build = cut.again(stripsFor(first).filter { it.id != walnut[3] })
    assertEquals(walnut.drop(2), build.cutFrom("wal14"))
    assertEquals(emptyList(), build.missing().walnut())
  }

  @Test
  fun aCutStripLyingAWayItMayNotIsNotKept() {
    val cut = started.cut14("1")
    fun lying(way: PartOrientation) =
      cut.again(stripsFor(first).map { it.copy(orientation = way) }).cutFrom("wal14").size
    // They were ripped 1-1/2" wide from 1-9/16" of thickness, which is the strip's height.
    assertEquals(3, lying(PartOrientation.FLAT))
    assertEquals(0, lying(PartOrientation.EDGE_ON))
  }

  @Test
  fun planAgainReleasesWhatItNoLongerUses() {
    val maple = stripsFor(first).filter { it.woodId == "hard-maple" }
    val rack = started.planAgain("1", maple, profile, 30)
    assertEquals(emptyMap(), rack.claims())
    val lost = rack.build("1").pieces.mapValues { it.value.lost }
    assertEquals(mapOf("wal9" to LostReason.RELEASED, "wal14" to LostReason.RELEASED), lost)
    assertEquals(rackW.pieces, rack.pieces)
  }

  @Test
  fun planAgainTakesNothingAnotherBoardHolds() {
    val other = Rack(listOf(PlanExamples.wal14)).started(first, "1")
    val rack = other.copy(pieces = other.pieces + PlanExamples.wal9).started(second, "2")
    assertEquals("2", rack.claims().ids()["wal9"])
    val again = rack.planAgain("1", stripsFor(first), profile, 30)
    assertEquals(mapOf("wal14" to "1", "wal9" to "2"), again.claims().ids())
  }
}
