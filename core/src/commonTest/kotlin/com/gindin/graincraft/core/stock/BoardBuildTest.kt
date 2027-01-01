package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Starting a board, and what it holds. */
class BoardBuildTest : BuildTestBase() {
  @Test
  fun exampleZ() {
    assertEquals(listOf("WAL 9", "WAL 14"), rackW.planned(first).labels())
    assertEquals(listOf("WAL 9", "WAL 14"), rackW.planned(second).labels())

    val started = rackW.started(first, "1")
    assertEquals(mapOf("wal9" to "1", "wal14" to "1"), started.claims().ids())
    assertEquals(emptyList(), started.unclaimed())
    assertEquals(4, started.planned(second).unplaced.walnut().size)

    val cut = started.cut14("1")
    assertEquals(mapOf("wal9" to "1"), cut.claims().ids())
    val offered = cut.planned(second)
    assertEquals(listOf("WAL 14"), offered.labels())
    assertEquals(end14, offered.pieces.single().piece.size)
    assertEquals(3, offered.pieces.single().sections.single().strips.size)
    assertEquals(1, offered.unplaced.walnut().size)
  }

  @Test
  fun startKeepsTheStripListAndWhatEachPieceGives() {
    val plan = rackW.planned(first)
    val rack = rackW.start("1", first, plan, 10)
    val pieces =
      mapOf(
        "wal9" to BuildPiece(plan.pieces[0].sections, 10),
        "wal14" to BuildPiece(plan.pieces[1].sections, 10),
      )
    assertEquals(
      listOf(BoardBuild("1", "first", "First", 10, null, stripsFor(first), pieces)),
      rack.builds,
    )
    assertEquals(rackW.pieces, rack.pieces)
    // There is no maple, so its strips stay to be bought.
    assertEquals(stripsFor(first) - walnutOf(first).toSet(), rack.build("1").missing())
  }

  @Test
  fun aBoardStartsWithNoLumberAtAll() {
    val rack = Rack().started(first, "1")
    assertEquals(stripsFor(first), rack.build("1").missing())
    assertEquals(emptyMap(), rack.claims())
  }

  @Test
  fun startRefusesAClaimedPiece() {
    val plan = rackW.planned(second)
    refused { rackW.started(first, "1").start("2", second, plan, 11) }
  }

  @Test
  fun startRefusesAPieceThatIsGoneOrChangedSinceThePlan() {
    val plan = rackW.planned(first)
    val thrownOut = rackW.remove("wal9", RemovalReason.DISCARDED, "", 5)
    refused { thrownOut.start("1", first, plan, 10) }
    refused { Rack(listOf(PlanExamples.wal14)).start("1", first, plan, 10) }
    val shorter = PlanExamples.wal9.size.copy(length = inch(20))
    refused { rackW.edit("wal9", shorter, "", null, "").start("1", first, plan, 10) }
    // Where a piece lies has nothing to do with what can be cut from it.
    val moved = rackW.edit("wal9", PlanExamples.wal9.size, "bin 2", null, "")
    assertEquals(2, moved.start("1", first, plan, 10).claims().size)
  }

  @Test
  fun startRefusesADesignInProgressAndATakenId() {
    val rack = rackW.started(first, "1")
    refused { rack.start("2", first, rack.planned(first), 11) }
    refused { rack.start("1", second, rack.planned(second), 11) }
  }

  @Test
  fun aPlanThatGivesAStripTwiceIsRefused() {
    val plan = rackW.planned(first)
    val twice = plan.copy(pieces = plan.pieces.map { it.copy(sections = plan.pieces[0].sections) })
    refused { rackW.start("1", first, twice, 10) }
    refused { rackW.start("1", first, plan.copy(strips = plan.strips + plan.strips[0]), 10) }
    refused { rackW.start("1", first, plan.copy(pieces = plan.pieces + plan.pieces[0]), 10) }
  }

  @Test
  fun aBoughtPieceIsClaimedForTheStripsStillMissing() {
    val started = Rack(listOf(PlanExamples.wal9)).started(first, "1")
    val bought = started.copy(pieces = started.pieces + PlanExamples.wal14)
    val build = bought.build("1")
    val plan = planLumber(build.missing(), bought.unclaimed(), profile)
    val rack = bought.claim("1", plan, 15)
    assertEquals(mapOf("wal9" to "1", "wal14" to "1"), rack.claims().ids())
    assertEquals(15, rack.build("1").pieces.getValue("wal14").claimedAtMillis)
    assertEquals(10, rack.build("1").pieces.getValue("wal9").claimedAtMillis)
    assertEquals(emptyList(), rack.build("1").missing().walnut())
  }

  @Test
  fun aStripThatIsNoLongerMissingIsNotClaimedAgain() {
    val spare = walnut(15, PlanExamples.wal14.size)
    val rack = rackW.started(first, "1").let { it.copy(pieces = it.pieces + spare) }
    refused { rack.claim("1", planLumber(stripsFor(first), listOf(spare), profile), 15) }
    // The same number, but a strip of another size than the board's.
    val longer = rack.build("1").missing().map { it.copy(woodId = "black-walnut") }
    refused { rack.claim("1", planLumber(longer, listOf(spare), profile), 15) }
  }

  @Test
  fun planOfShowsWhatIsCutAndWhatIsMissing() {
    val rack = rackW.started(first, "1").cut14("1", spoiled = setOf(walnutOf(first)[1].id))
    val build = rack.build("1")
    val plan = rack.planOf(build)
    assertEquals(listOf("WAL 9" to false, "WAL 14" to true), plan.pieces.map { it.key() })
    assertEquals(build.strips, plan.strips)
    assertEquals(build.missing(), plan.unplaced)
    assertEquals(build.pieces.getValue("wal9").sections, plan.pieces[0].sections)
    val released = rack.release("1", "wal9", LostReason.RELEASED)
    assertEquals(listOf("WAL 14"), released.planOf(released.build("1")).labels())
  }

  @Test
  fun theCutsThatServeAnotherStripListHaveItsStrips() {
    val rack = rackW.started(first, "1").cut14("1")
    val build = rack.build("1")
    val reversed = stripsFor(first).reversed()
    val plan = rack.cutsServing(build, reversed)
    assertEquals(listOf("WAL 14" to true), plan.pieces.map { it.key() })
    assertEquals(3, plan.pieces.single().gives.size)
    assertEquals(reversed.map { it.copy(id = 0) }, plan.strips.map { it.copy(id = 0) })
    val longer = reversed.map { it.copy(length = it.length + inch(1)) }
    assertEquals(emptyList(), rack.cutsServing(build, longer).pieces)
  }

  private fun PlannedPiece.key() = piece.label.toString() to cut

  @Test
  fun releaseKeepsWhyAndNeedsTheStripsAgain() {
    val rack = rackW.started(first, "1").release("1", "wal9", LostReason.REMOVED)
    assertEquals(mapOf("wal14" to "1"), rack.claims().ids())
    assertEquals(LostReason.REMOVED, rack.build("1").pieces.getValue("wal9").lost)
    assertEquals(1, rack.build("1").missing().walnut().size)
    refused { rack.release("1", "wal9", LostReason.RELEASED) }
    refused { rack.release("1", "wal20", LostReason.RELEASED) }
    refused { rack.release("2", "wal14", LostReason.RELEASED) }
    refused { rack.cut14("1").release("1", "wal14", LostReason.RELEASED) }
  }

  @Test
  fun aReleasedPieceCanBeClaimedAgain() {
    val rack = rackW.started(first, "1").release("1", "wal9", LostReason.RELEASED)
    val build = rack.build("1")
    val again = rack.claim("1", planLumber(build.missing(), rack.unclaimed(), profile), 15)
    assertEquals(rackW.started(first, "1").claims().keys, again.claims().keys)
    assertNull(again.build("1").pieces.getValue("wal9").lost)
  }

  @Test
  fun stopFreesUncutPiecesAndLeavesCutOnes() {
    val cut = rackW.started(first, "1").cut14("1")
    val stopped = cut.stop("1")
    assertEquals(emptyList(), stopped.builds)
    assertEquals(cut.pieces, stopped.pieces)
    assertEquals(listOf("WAL 9", "WAL 14", "WAL 14.1"), stopped.unclaimed().map { "${it.label}" })
    refused { stopped.stop("1") }
  }

  @Test
  fun markBuiltNeedsNoClaims() {
    val started = rackW.started(first, "1")
    refused { started.markBuilt("1", 30) }
    val cut = started.cut14("1")
    refused { cut.markBuilt("1", 30) }
    val built = cut.release("1", "wal9", LostReason.RELEASED).markBuilt("1", 30)
    assertEquals(30, built.build("1").builtAtMillis)
    assertEquals(emptyMap(), built.claims())
    // Its record is kept, so nothing changes it any more.
    refused { built.stop("1") }
    val odd = started.copy(builds = started.builds.map { it.copy(builtAtMillis = 30) })
    assertEquals(listOf("WAL 9", "WAL 14"), odd.unclaimed().map { "${it.label}" })
    refused { built.markBuilt("1", 31) }
    refused { built.claim("1", built.planned(first), 31) }
    refused { built.planAgain("1", stripsFor(first), profile, 31) }
  }

  @Test
  fun aBuiltDesignIsStartedAgain() {
    assertNull(Rack().buildOf("first"))
    var rack = Rack().started(first, "1", at = 10).markBuilt("1", 20)
    assertEquals("1", rack.buildOf("first")?.id)
    rack = rack.started(first, "2", at = 30)
    assertEquals("2", rack.buildOf("first")?.id)
    rack = rack.markBuilt("2", 40).started(second, "3")
    assertEquals("2", rack.buildOf("first")?.id)
    assertEquals(listOf("1", "2", "3"), rack.builds.map { it.id })
    // The one in progress, though another was finished after it was started.
    rack =
      rack.copy(
        builds = rack.builds.map { if (it.id == "1") it.copy(builtAtMillis = null) else it },
      )
    assertEquals("1", rack.buildOf("first")?.id)
  }

  @Test
  fun twoBuildsWithOneIdAreRefused() {
    val build = rackW.started(first, "1").build("1")
    refused { rackW.copy(builds = listOf(build, build.copy(designId = "second"))) }
  }

  /** As a sync leaves it until the two racks' boards are settled. */
  private fun claimedTwice(): Rack {
    val one = rackW.started(first, "b", at = 10)
    return one.copy(builds = rackW.started(second, "a", at = 11).builds + one.builds)
  }

  @Test
  fun ofTwoBoardsClaimingOnePieceTheFirstStartedHoldsIt() {
    val rack = claimedTwice()
    assertEquals(mapOf("wal9" to "b", "wal14" to "b"), rack.claims().ids())
    val together = rack.copy(builds = rack.builds.map { it.copy(startedAtMillis = 10) })
    assertEquals(setOf("a"), together.claims().values.map { it.id }.toSet())
    refused { rack.cut14("a") }
    val cut = rack.cut14("b")
    assertEquals(mapOf("wal9" to "b"), cut.claims().ids())
    assertEquals(LostReason.CLAIMED_ELSEWHERE, cut.build("a").pieces.getValue("wal14").lost)
  }

  @Test
  fun aPieceAndAStripThatNobodyKnowsCrashNothing() {
    val started = rackW.started(first, "1")
    val build = started.build("1")
    val strange = PlanSection(inch(5), listOf(PlacedStrip(99, inch(1), inch(1))))
    val odd =
      build.copy(
        pieces =
          mapOf(
            "gone" to build.pieces.getValue("wal9"),
            "wal14" to BuildPiece(listOf(strange), 10),
          ),
        cuts =
          listOf(
            BuildCut(
              "x",
              "gone too",
              end14,
              build.pieces.getValue("wal9").sections,
              build.strips,
              4,
              5,
            ),
          ),
      )
    val rack = started.copy(builds = listOf(odd))
    assertEquals(mapOf("gone" to "1", "wal14" to "1"), rack.claims().ids())
    val plan = rack.planOf(odd)
    assertEquals(listOf("WAL 14"), plan.labels())
    // The board has no use for the strip that is to come from it.
    assertEquals(emptyList(), plan.pieces.single().sections)
    assertEquals(3, odd.missing().walnut().size)
    refused { rack.recordCuts("1", "gone", RecordedCuts(null), ::newId, 20) }
    refused { rackW.cut("gone", RecordedCuts(null), ::newId, 20) }
    assertEquals(
      LostReason.REMOVED,
      rack.releaseMisfits("gone", profile).build("1").pieces["gone"]?.lost,
    )
    assertEquals(emptyList(), rack.cut14("1", setOf(99)).build("1").cutFrom("wal14"))
    val again = rack.planAgain("1", stripsFor(first), profile, 20)
    // The three strips left take one section of WAL 14, less wood than with one of them from WAL 9.
    assertEquals(listOf("WAL 14"), again.planOf(again.build("1")).labels())
    assertEquals(emptyMap(), rack.stop("1").claims())
    assertTrue(rack.release("1", "gone", LostReason.RELEASED).claims().keys == setOf("wal14"))
  }

  @Test
  fun aCutStripWithNoSizeIsNotShown() {
    val cut = rackW.started(first, "1").cut14("1")
    val build = cut.build("1")
    val kept = build.cuts.single().strips.take(1)
    val odd = build.copy(cuts = build.cuts.map { it.copy(strips = kept) })
    val rack = cut.copy(builds = listOf(odd))
    val shown = rack.planOf(odd).pieces.single { it.cut }
    assertEquals(kept.map { it.id }, shown.sections.flatMap { it.strips }.map { it.stripId })
    // They were cut, so they are not to be cut again.
    assertEquals(build.missing(), odd.missing())
    assertEquals(3, rack.changeStrips("1", stripsFor(first)).build("1").cutFrom("wal14").size)
  }

  private fun Rack.claimedAt(pieceId: String) = build("1").pieces.getValue(pieceId).claimedAtMillis

  private fun Rack.claimRest(at: Long): Rack =
    claim("1", planLumber(build("1").missing(), unclaimed(), profile), at)

  /** Devices tell a claim from the one before it by this number, whatever their clocks say. */
  @Test
  fun aPieceIsNeverClaimedTwiceAtOneTime() {
    for (now in listOf(10L, 3L)) {
      val started = rackW.started(first, "1", at = 10)
      assertEquals(10, started.claimedAt("wal14"))
      val released = started.release("1", "wal14", LostReason.RELEASED)
      val again = released.claimRest(now)
      assertEquals(11, again.claimedAt("wal14"))
      assertEquals(10, again.claimedAt("wal9"))
      assertEquals(12, again.planAgain("1", stripsFor(first), profile, now).claimedAt("wal14"))
      // The claim that was cut is remembered in the cut, and the next is later than that one.
      val spoiled = setOf(walnutOf(first)[1].id)
      val cut = again.cut14("1", spoiled, now)
      assertEquals(listOf(11L), cut.build("1").cuts.map { it.claimedAtMillis })
      val end = cut.claimRest(now)
      assertEquals(12, end.claimedAt("wal14"))
      // Another piece's claims are no reason to leave the clock.
      assertEquals(now, end.build("1").claimTime("another", now))
      val both = end.recordCuts("1", "wal14", RecordedCuts(null), ::newId, now)
      assertEquals(listOf(11L, 12L), both.build("1").cuts.map { it.claimedAtMillis })
    }
    // With a clock that runs, the time is the clock's.
    val later = rackW.started(first, "1").release("1", "wal14", LostReason.RELEASED).claimRest(50)
    assertEquals(50, later.claimedAt("wal14"))
  }

  /** So that a claim can be told from one made before the piece was cut, on any device. */
  @Test
  fun aClaimRemembersTheLastCutOfItsPiece() {
    fun Rack.remembered() = build("1").pieces.getValue("wal14").pieceCutAtMillis
    val started = rackW.started(first, "1")
    assertEquals(null, started.remembered())
    val cut = started.cut14("1", setOf(walnutOf(first)[1].id), at = 20)
    // The clock has gone back since.
    val end = cut.claimRest(15)
    assertEquals(15, end.claimedAt("wal14"))
    assertEquals(20, end.remembered())
    val both = end.recordCuts("1", "wal14", RecordedCuts(end14), ::newId, 15)
    assertEquals(21, both.piece("wal14").cutAtMillis)
    assertEquals(listOf(20L, 21L), both.build("1").cuts.map { it.cutAtMillis })

    // Every way to claim, for a piece that was cut for no board.
    val before = rackW.cut("wal14", RecordedCuts(PlanExamples.wal14.size), ::newId, 5)
    assertEquals(5, before.started(first, "1").remembered())
    assertEquals(20, cut.planAgain("1", stripsFor(first), profile, 30).remembered())
    // A cut that left the size as it was isn't in a plan made before it, but it is in the rack.
    val late = before.cut("wal14", RecordedCuts(PlanExamples.wal14.size), ::newId, 6)
    assertEquals(6, late.start("1", first, before.planned(first), 10).remembered())
  }

  /** What doesn't cut the piece leaves a claim that stands as one on the piece as it is. */
  @Test
  fun aClaimKeepsToItsPieceThroughEveryOtherChange() {
    val cut = rackW.started(first, "1").cut14("1", setOf(walnutOf(first)[1].id), at = 20)
    val rack = cut.claimRest(15)
    val claim = rack.build("1").pieces.getValue("wal14")
    val changes =
      listOf<Rack.() -> Rack>(
        { edit("wal14", end14, "elsewhere", 5, "note").releaseMisfits("wal14", profile) },
        {
          edit("wal14", end14.copy(width = inch(6)), "", null, "").releaseMisfits("wal14", profile)
        },
        { restore("wal14") },
        { keepAnyway("wal14", true) },
        { relabelDone("wal14") },
      )
    for (change in changes) {
      val now = rack.change()
      assertEquals(claim, now.build("1").pieces["wal14"])
      assertEquals(claim.pieceCutAtMillis, now.piece("wal14").cutAtMillis)
    }
  }

  /** The clock went back between the two cuts. */
  @Test
  fun cutsOfOnePieceAreShownInTheOrderTheyWereMade() {
    val cut = rackW.started(first, "1").cut14("1", setOf(walnutOf(first)[1].id), at = 20)
    val rack = cut.claimRest(12).recordCuts("1", "wal14", RecordedCuts(null), ::newId, 13)
    val shown = rack.planOf(rack.build("1")).pieces.filter { it.piece.id == "wal14" }
    assertEquals(listOf(PlanExamples.wal14.size, end14), shown.map { it.piece.size })
  }

  @Test
  fun aClaimedPieceIsNeitherCutNorRemovedOnItsOwn() {
    val rack = rackW.started(first, "1")
    refused { rack.cut("wal14", RecordedCuts(end14), ::newId, 20) }
    refused { rack.remove("wal14", RemovalReason.DISCARDED, "", 20) }
    val released = rack.release("1", "wal14", LostReason.REMOVED)
    assertEquals(20, released.cut("wal14", RecordedCuts(end14), ::newId, 20).pieces[0].cutAtMillis)
    val removed = released.remove("wal14", RemovalReason.DISCARDED, "", 20)
    assertEquals(listOf("WAL 9"), removed.inRack().map { "${it.label}" })
  }

  @Test
  fun restoringAPieceBringsNoClaimBack() {
    // Removed on another device while it was claimed here.
    val gone = PlanExamples.wal14.copy(removed = Removal(15, RemovalReason.DISCARDED))
    val started = rackW.started(first, "1")
    val rack = started.copy(pieces = listOf(gone, PlanExamples.wal9)).restore("wal14")
    assertEquals(mapOf("wal9" to "1"), rack.claims().ids())
    assertEquals(LostReason.REMOVED, rack.build("1").pieces.getValue("wal14").lost)
    assertEquals(listOf("WAL 14"), rack.unclaimed().map { "${it.label}" })
    // A piece that was never gone keeps its claim.
    assertEquals(started, started.restore("wal14"))
  }

  @Test
  fun anEditedPieceKeepsItsClaimWhileItsStripsFit() {
    val rack = rackW.started(first, "1")
    // Two kerfs and three strips 1-1/2" wide need 4-3/4" of usable width, and 1/4" of rough edge.
    val exact = PlanExamples.wal14.size.copy(width = inch(5), length = inch(23))
    val fits = rack.edit("wal14", exact, "", null, "")
    assertEquals(fits, fits.releaseMisfits("wal14", profile))
    assertEquals(setOf("wal9", "wal14"), fits.claims().keys)
    for (size in
      listOf(exact.copy(width = inch(4, 15, 16)), exact.copy(length = inch(22, 15, 16)))) {
      val rackNow = rack.edit("wal14", size, "", null, "").releaseMisfits("wal14", profile)
      assertEquals(LostReason.CHANGED, rackNow.build("1").pieces.getValue("wal14").lost)
      assertEquals(mapOf("wal9" to "1"), rackNow.claims().ids())
      assertEquals(3, rackNow.build("1").missing().walnut().size)
    }
    val thin = PlanExamples.surfaced(inch(1, 1, 2), inch(6), inch(50))
    assertEquals(
      setOf("wal9"),
      rack.edit("wal14", thin, "", null, "").releaseMisfits("wal14", profile).claims().keys,
    )
  }

  @Test
  fun thePieceIsCheckedWithTheKerfThereIsNow() {
    val exact = PlanExamples.wal14.copy(size = PlanExamples.wal14.size.copy(width = inch(5)))
    val rack = Rack(listOf(exact, PlanExamples.wal9)).started(first, "1")
    val wider = profile.copy(kerf = inch(0, 5, 32))
    assertEquals(setOf("wal9"), rack.releaseMisfits("wal14", wider).claims().keys)
    // A claim the kerf alone has made too tight stays until Plan again, whatever else is edited.
    assertEquals(rack, rack.releaseMisfits("wal9", wider))
    // Along the board too: two sections of 23" and the cut between them.
    val long =
      Rack(listOf(walnut(7, PlanExamples.surfaced(inch(1, 3, 4), inch(6), inch(46, 1, 8)))))
    val two = long.started(first, "1")
    assertEquals(2, two.build("1").pieces.getValue("wal7").sections.size)
    assertEquals(two, two.releaseMisfits("wal7", profile))
    assertEquals(emptyMap(), two.releaseMisfits("wal7", wider).claims())
  }

  @Test
  fun aBoardKnowsWhetherItsClaimsCanStillBeCut() {
    val rack = rackW.started(first, "1")
    assertTrue(rack.claimsFit(rack.build("1"), profile))
    // 3 × 1-1/2" and two kerfs leave 1-1/4" of WAL 14's 6", so the saw may take 3/4" each time.
    assertTrue(rack.claimsFit(rack.build("1"), profile.copy(kerf = inch(0, 3, 4))))
    assertFalse(rack.claimsFit(rack.build("1"), profile.copy(kerf = inch(0, 7, 8))))
    val short = PlanExamples.wal9.size.copy(length = inch(22))
    val edited = rack.edit("wal9", short, "", null, "")
    assertFalse(edited.claimsFit(edited.build("1"), profile))
    val lost = edited.release("1", "wal9", LostReason.RELEASED)
    assertTrue(lost.claimsFit(lost.build("1"), profile))
    val gone = Removal(15, RemovalReason.USED)
    val removed = rack.copy(pieces = rack.pieces.map { it.copy(removed = gone) })
    assertFalse(removed.claimsFit(removed.build("1"), profile))
  }

  @Test
  fun aPieceThatIsReleasedCanBeRemoved() {
    val rack = rackW.started(first, "1").loseClaims("wal9", LostReason.REMOVED)
    assertEquals(LostReason.REMOVED, rack.build("1").pieces.getValue("wal9").lost)
    assertEquals(listOf("WAL 9"), rack.unclaimed().map { "${it.label}" })
    assertEquals(1, rack.remove("wal9", RemovalReason.USED, "", 30).inRack().size)
  }

  /** As after two devices started it: a design that is deleted holds nothing. */
  @Test
  fun everyBoardInProgressOfADesignIsStopped() {
    val rack = rackW.started(first, "1")
    val twice = rack.copy(builds = rack.builds + rack.build("1").copy(id = "2"))
    val built = rack.build("1").copy(id = "3", pieces = emptyMap(), builtAtMillis = 5)
    val other = rack.build("1").copy(id = "4", designId = "second", pieces = emptyMap())
    val all = twice.copy(builds = twice.builds + built + other)
    assertEquals(listOf("3", "4"), all.stopAll("first").builds.map { it.id })
  }

  @Test
  fun leftoversThatWereCheckedSaySoNoMore() {
    val cutTwice = rackW.copy(pieces = rackW.pieces.map { it.copy(checkLeftovers = true) })
    val checked = cutTwice.leftoversChecked("wal14")
    assertEquals(listOf(false, true), checked.pieces.map { it.checkLeftovers })
  }

  /** For a board that the quick search leaves short, so that the longer one goes on. */
  @Test
  fun theLongerSearchLeavesClaimedPiecesToTheirBoard() {
    val real = RealDesigns.all.single { it.name == "end pixel initials" }
    val parts = compiled(real.design).cutList
    val strips = stripsOf(parts)
    val enough = RealRacks.of(strips, real.shop).getValue("enough")
    val more = enough.mapIndexed { i, piece ->
      piece.copy(id = "more$i", label = PieceLabel("MORE", listOf(i + 1)))
    }
    val rack = Rack(enough + more)
    val plan = planLumber(strips, enough, real.shop)
    val started = rack.start("1", real.design, plan, 10)
    val taken = plan.pieces.map { it.piece.id }.toSet()
    assertEquals(taken, started.claims().keys)

    val offered = started.unclaimed()
    assertFalse(planStripsQuickly(strips, offered, real.shop).isBest)
    val other = planStrips(strips, offered, real.shop).plan
    assertEquals(emptySet(), other.pieces.map { it.piece.id }.toSet() intersect taken)
    val both = started.start("2", real.design.copy(id = "other"), other, 20)
    assertEquals(other.pieces.size, both.claims().values.count { it.id == "2" })
  }

  @Test
  fun aRemovedPieceIsReleasedAsRemovedAndCutsAreLeftAlone() {
    val cut = rackW.started(first, "1").cut14("1")
    val gone = Removal(15, RemovalReason.USED)
    val rack = cut.copy(pieces = cut.pieces.map { it.copy(removed = gone) })
    val settled = rack.releaseMisfits("wal9", profile)
    assertEquals(LostReason.REMOVED, settled.build("1").pieces.getValue("wal9").lost)
    assertEquals(cut.build("1").cuts, settled.build("1").cuts)
    assertEquals(rack, rack.releaseMisfits("wal14", profile))
    // Why a claim was lost is not told differently later.
    val released = cut.release("1", "wal9", LostReason.RELEASED).copy(pieces = rack.pieces)
    assertEquals(released, released.releaseMisfits("wal9", profile))
    // A built board's record is not touched.
    val built = rack.copy(builds = rack.builds.map { it.copy(builtAtMillis = 30) })
    assertEquals(built, built.releaseMisfits("wal9", profile))
  }

  @Test
  fun theSameDesignOnTwoDevicesIsToldByTheEarlierStart() {
    val rack = claimedTwice()
    val same = rack.copy(builds = rack.builds.map { it.copy(designId = Examples.a.id) })
    assertEquals("b", same.buildOf(Examples.a.id)?.id)
    assertFalse(same.builds.any { it.builtAtMillis != null })
  }
}
