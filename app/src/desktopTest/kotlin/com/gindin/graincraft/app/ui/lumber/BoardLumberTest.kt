package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.RemovalReason
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** A board's plan follows the rack, the shop and the design. */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardLumberTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private val a = PreviewExamples.compile(PreviewExamples.a)

  private fun board(
    store: FakeWorkspaceStore = storeWith(PlanLumber.w),
    compute: CoroutineDispatcher = Dispatchers.Unconfined,
  ) = PlannedBoard(a, store, compute)

  @Test
  fun anOffcutAndALongBoardShareTheWalnut() {
    val state = board().ready()

    assertSame(a, state.compiled)
    assertEquals(
      listOf("wal9" to 1, "wal14" to 3),
      state.plan.pieces.map { p -> p.piece.id to p.sections.sumOf { it.strips.size } },
    )
    assertEquals(inch(26, 7, 8), state.left("wal14").sizes.end?.length)
    assertEquals(inch(0, 7, 8), state.left("wal9").sizes.end?.length)
    assertEquals(listOf("hard-maple"), state.shopping.lines.map { it.lumber.speciesId })
  }

  @Test
  fun aPieceRemovedFromTheRackPlansAgain() {
    val board = board()

    board.rack.update { it.remove("wal9", RemovalReason.USED, "", 42L) }

    val state = board.ready()
    assertEquals(listOf("wal14"), state.plan.pieces.map { it.piece.id })
    assertEquals(setOf("wal14"), state.leftovers.keys.map { it.piece.id }.toSet())
    assertEquals(listOf("wal14"), state.pieces.map { it.id })
  }

  @Test
  fun aWiderKerfPlansAgain() {
    val board = board()

    board.profile.value = ShopProfile(kerf = inch(0, 1, 4))

    val state = board.ready()
    assertEquals(inch(0, 1, 4), state.profile.kerf)
    assertEquals(inch(26, 3, 4), state.left("wal14").sizes.end?.length)
  }

  @Test
  fun anotherDesignPlansAgainAndNoneHasNoPlan() {
    val board = board()
    val b = PreviewExamples.compile(PreviewExamples.b)

    board.compiled.tryEmit(b)
    assertSame(b, board.ready().compiled)

    board.compiled.tryEmit(null)
    assertNull(board.lumber.state.value)
  }

  @Test
  fun theSameCompileDoesNotPlanAgain() {
    val board = board()
    val before = board.ready()

    board.compiled.tryEmit(a)

    assertSame(before, board.ready())
  }

  /** The screen looks for its own compile, and one equal to it is not it. */
  @Test
  fun aCompileEqualToTheLastIsStillFollowed() {
    val board = board()
    val again = PreviewExamples.compile(PreviewExamples.a)
    assertEquals(a, again)
    assertNotSame(a, again)

    board.compiled.tryEmit(again)

    assertSame(again, board.ready().compiled)
  }

  @Test
  fun aRackThatIsLockedHasNoPlan() {
    for (locked in listOf(RackLoad.Newer, RackLoad.Unreadable("rack.json"))) {
      assertNull(board(store = FakeWorkspaceStore(rack = locked)).lumber.state.value)
    }
  }

  /** Three strips and two kerfs fit `WAL 14` as it is, and not with a saw of this width. */
  @Test
  fun aWiderKerfMakesTheClaimStale() {
    val board = board()
    board.startWithout()
    assertFalse(board.ready().stale)

    board.profile.value = ShopProfile(kerf = inch(0, 7, 8))

    val state = board.ready()
    assertTrue(state.stale)
    assertSame(a, state.guide)
    assertEquals(setOf("wal9", "wal14"), board.claimed())
  }
}

private fun BoardLumberState.left(id: String) =
  leftovers.getValue(plan.pieces.single { it.piece.id == id })
