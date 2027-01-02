package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.editor.inchFormatter
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.packet.PacketLumber
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.loseClaims
import com.gindin.graincraft.core.stock.shoppingFor
import com.gindin.graincraft.core.units.Length
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private val a = PreviewExamples.compile(PreviewExamples.a)

/** What the tab knows of a board that holds its lumber. */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardInProgressTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  /** The maple is still to buy, which keeps nobody from starting. */
  @Test
  fun aBoardHoldsThePlanItWasStartedWith() {
    val board = PlannedBoard(a)
    val before = board.ready()

    board.startWithout()

    val state = board.ready()
    assertEquals("new", assertNotNull(state.build).id)
    assertEquals(setOf("wal9", "wal14"), board.claimed())
    assertEquals(before.plan, state.plan)
    assertEquals(before.leftovers, state.leftovers)
    assertEquals(before.shopping, state.shopping)
    assertEquals(before.guide, state.guide)
    assertFalse(state.stale)
    // It holds all the lumber there is, and still shows.
    assertEquals(emptyList(), state.pieces)
    assertSame(state, state.beside(a))
    assertNotNull(state.beside(a.copy()))
  }

  @Test
  fun startingWithoutAPieceLeavesItFree() {
    val board = PlannedBoard(a)
    board.startWithout("wal9")
    assertEquals(listOf("wal14" to 4), board.ready().cutFrom)
    assertEquals(listOf("wal9"), board.ready().pieces.map { it.id })
  }

  @Test
  fun aBoardPlansAroundWhatOthersHoldAndNamesIt() {
    val rack = Rack(PlanLumber.w + PlanLumber.map2).started(walnutEndGrain, "1")
    val board = PlannedBoard(a, storeOf(rack))
    val state = board.ready()
    assertEquals(emptyList(), state.cutFrom)
    val held = listOf("map2", "wal9", "wal14").map { it to "Walnut end grain" }
    assertEquals(held, state.inUse.map { (piece, by) -> piece.id to by })
    assertSame(state, state.beside(a))

    board.names.value = mapOf("other" to "Renamed")
    assertEquals(setOf("Renamed"), board.ready().inUse.map { it.second }.toSet())
  }

  @Test
  fun lumberAddedLaterIsOfferedAndTaken() {
    val board = PlannedBoard(a)
    board.startWithout()
    assertNull(board.ready().offer)

    board.rack.update { it.copy(pieces = it.pieces + PlanLumber.map2) }
    val offer = assertNotNull(board.ready().offer)
    assertEquals(listOf("map2" to 4), offer.pieces.map { it.piece.id to it.gives.size })
    // It is in the shop already, so nobody should buy it.
    assertTrue(board.ready().shopping.nothingToBuy)

    board.lumber.claimOffer()
    assertEquals(setOf("wal9", "wal14", "map2"), board.claimed())
    assertNull(board.ready().offer)
    assertTrue(board.ready().shopping.nothingToBuy)
  }

  /** Another board claims what was offered, it is cut for something else, or it is removed. */
  @Test
  fun whatIsNoLongerOfferedIsToBuyAgain() {
    val goes =
      listOf<(Rack) -> Rack>(
        { it.started(walnutEndGrain, "2") },
        { it.cut("map2", RecordedCuts(null, emptyList()), { "left" }, 50) },
        { it.remove("map2", RemovalReason.USED, "", 50) },
      )
    for (gone in goes) {
      val board = PlannedBoard(a)
      board.startWithout()
      val before = board.ready().shopping
      assertFalse(before.nothingToBuy)
      board.rack.update { it.copy(pieces = it.pieces + PlanLumber.map2) }
      assertTrue(board.ready().shopping.nothingToBuy)

      board.rack.update(gone)
      assertNull(board.ready().offer)
      assertEquals(before, board.ready().shopping)
    }
  }

  @Test
  fun stoppingFreesTheLumber() {
    val board = PlannedBoard(a)
    val before = board.ready()
    board.startWithout()
    board.lumber.stop()
    assertEquals(emptySet(), board.claimed())
    assertNull(board.ready().build)
    assertEquals(before.plan, board.ready().plan)
  }
}

/** What a board in progress does with its own pieces. */
@OptIn(ExperimentalCoroutinesApi::class)
class HeldPiecesTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  /** Its WAL 14 could give the strip that is missing now, and no other board is in the way. */
  @Test
  fun aBoardsOwnPieceIsNotInUseForAnother() {
    val rack = Rack(PlanLumber.w).started(PreviewExamples.a, "1")
    val left = rack.copy(pieces = listOf(PlanLumber.wal14)).loseClaims("wal9", LostReason.REMOVED)
    val state = PlannedBoard(a, storeOf(left)).ready()
    assertEquals(listOf("wal14" to 3), state.cutFrom)
    assertEquals(emptyList(), state.inUse)
  }

  private suspend fun packet(rack: Rack, design: CompiledDesign = a): PacketLumber? =
    LumberPlanner()
      .packetLumber(
        design,
        RackLoad.Ready(rack),
        ShopProfile(),
        PreviewExamples.woods,
        inchFormatter,
      )

  @Test
  fun thePacketHasWhatTheBoardHolds() = runTest {
    val rack = Rack(PlanLumber.w)
    val free = assertNotNull(packet(rack))
    assertFalse(free.held)
    val started = rack.started(PreviewExamples.a, "1")
    assertEquals(free.copy(held = true), packet(started))
    // For another version of the board it would be wrong.
    val longer = a.cutList.map { it.copy(length = it.length + Length.inches(1)) }
    assertEquals(emptyList(), packet(started, a.copy(cutList = longer))?.plan?.pieces)
  }

  /** As its tab does: what is offered is not to buy, and the maple too short for it is named. */
  @Test
  fun thePacketHasWhatTheBoardIsOffered() = runTest {
    val started = Rack(PlanLumber.w).started(PreviewExamples.a, "1")
    suspend fun with(vararg more: StockPiece) =
      assertNotNull(packet(started.copy(pieces = started.pieces + more)))
    val offered = with(PlanLumber.map2)
    assertEquals(listOf("map2"), offered.offer?.pieces?.map { it.piece.id })
    assertEquals(true, offered.shopping?.nothingToBuy)
    assertNull(offered.notPlanned)

    val short = with(PlanLumber.map1)
    assertNull(short.offer)
    assertEquals(false, short.shopping?.nothingToBuy)
    assertEquals("Not planned from your lumber: 4 Hard Maple strips.", short.notPlanned)
    // A board not started says it too.
    val free = assertNotNull(packet(Rack(PlanLumber.w + PlanLumber.map1)))
    assertEquals(short.notPlanned, free.notPlanned)
  }

  /** `WAL 9` is offered for one walnut strip. The other, and all the maple, is to buy. */
  @Test
  fun theTabAndThePacketHaveOneShoppingList() = runTest {
    val small = PlanLumber.wal14.size.copy(width = inch(4), length = inch(30))
    val started = Rack(listOf(PlanLumber.wal14.copy(size = small))).started(PreviewExamples.a, "1")
    val rack = started.copy(pieces = started.pieces + PlanLumber.wal9)
    val tab = PlannedBoard(a, storeOf(rack)).ready()
    assertEquals(listOf("wal9" to 1), tab.offer?.pieces?.map { it.piece.id to it.gives.size })
    assertEquals(
      mapOf("black-walnut" to 1, "hard-maple" to 4),
      tab.offer?.unplaced?.groupingBy { it.woodId }?.eachCount(),
    )
    assertEquals(shoppingFor(assertNotNull(tab.offer).unplaced, ShopProfile()), tab.shopping)
    assertEquals(tab.shopping, packet(rack)?.shopping)
  }
}

/** Planning a board in progress again for the design as it is now. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlanAgainTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  /** Too long for `WAL 9`, and for more than one section of `WAL 14`. */
  private val longer = a.copy(cutList = a.cutList.map { it.copy(length = it.length + inch(2)) })

  @Test
  fun aChangedBoardKeepsItsClaimsUntilItIsPlannedAgain() {
    val board = PlannedBoard(a)
    board.startWithout()

    board.compiled.tryEmit(longer)
    val stale = board.ready()
    assertTrue(stale.stale)
    assertSame(longer, stale.guide)
    assertEquals(setOf("wal9", "wal14"), board.claimed())
    assertNull(stale.offer)

    board.lumber.planAgain()
    val again = board.ready()
    assertFalse(again.stale)
    assertNotSame(longer, again.guide)
    assertEquals(listOf("wal14" to 3), again.cutFrom)
    assertEquals(setOf("wal14"), board.claimed())
    assertEquals("new", again.build?.id)
  }

  /** A board in progress again changes only when asked: the request doesn't outlive its plan. */
  @Test
  fun aLaterChangeIsNotPlannedByItself() {
    val board = PlannedBoard(a)
    board.startWithout()
    board.lumber.planAgain()
    board.compiled.tryEmit(longer)
    assertTrue(board.ready().stale)
  }

  @Test
  fun aLongSearchIsToldOfAndHoldsTheLumberMeanwhile() {
    val long = started()
    long.each = 450
    long.board.lumber.planAgain()
    long.after(400)
    val checking = long.board.lumber.state.value as CheckingLumber
    assertEquals("MAP 1", "${checking.trying}")
    assertNotNull(checking.build)
    val before = long.board.claimed()
    assertEquals(setOf("wal9", "wal14", "map2"), before)

    val tried = long.tried.size
    long.board.lumber.planAgain()
    long.after(0)
    assertEquals(tried, long.tried.size)
    long.after(5_000)
    assertFalse(long.board.ready().stale)
  }

  @Test
  fun aPieceThatGoesMeanwhileIsNotPlannedOn() {
    val long = started()
    long.each = 450
    long.board.lumber.planAgain()
    long.after(1_000)
    long.board.rack.update {
      it.loseClaims("wal9", LostReason.REMOVED).remove("wal9", RemovalReason.USED, "", 50)
    }
    long.after(5_000)
    assertEquals(setOf("wal14", "map2"), long.board.claimed())
    assertEquals(4, long.board.ready().cutFrom.single { it.first == "wal14" }.second)
  }

  /** The plan is there before the change is heard of, and can't be claimed any more. */
  @Test
  fun aPieceThatGoesAsThePlanIsDoneIsPlannedAround() {
    val time = TestCoroutineScheduler()
    var atTheEnd = {}
    val planner =
      LumberPlanner(
        full = { strips, pieces, shop, trying ->
          planWhileWanted(strips, pieces, shop, trying).also { atTheEnd() }
        },
      )
    val board = PlannedBoard(a, compute = StandardTestDispatcher(time), planner = planner)
    time.advanceUntilIdle()
    board.lumber.starting.open()
    time.advanceUntilIdle()
    assertTrue(board.lumber.start(emptySet()))
    board.compiled.tryEmit(a.copy(cutList = a.cutList.map { it.copy(length = inch(22)) }))
    time.advanceUntilIdle()

    atTheEnd = {
      atTheEnd = {}
      board.rack.update { it.copy(pieces = it.pieces.filter { p -> p.id != "wal9" }) }
    }
    board.lumber.planAgain()
    time.advanceUntilIdle()
    assertFalse(board.ready().stale)
    assertEquals(setOf("wal14"), board.claimed())
  }

  @Test
  fun stoppingEndsTheSearch() {
    val long = started()
    long.each = 450
    long.board.lumber.planAgain()
    long.after(1_000)
    long.board.lumber.stop()
    long.after(5_000)
    assertEquals(emptySet(), long.board.claimed())
    assertNull(long.board.ready().build)
  }

  private fun started(): SearchedBoard {
    val long = SearchedBoard(each = 1)
    long.after(5_000)
    long.board.lumber.starting.open()
    long.after(5_000)
    assertTrue(long.board.lumber.start(emptySet()))
    // The plan of the very same strips is known, and takes no search.
    val shorter = a.cutList.map { it.copy(length = it.length - inch(1)) }
    long.board.compiled.tryEmit(a.copy(cutList = shorter))
    long.after(5_000)
    assertTrue(long.board.ready().stale)
    return long
  }
}
