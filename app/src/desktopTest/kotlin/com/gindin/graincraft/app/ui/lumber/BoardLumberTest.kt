package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** A board's plan follows the rack, the shop and the design. */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardLumberTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private val a = PreviewExamples.compile(PreviewExamples.a)

  /** Example A over [pieces], with every input a test can change. */
  private inner class Board(
    pieces: List<StockPiece> = PlanLumber.w,
    store: FakeWorkspaceStore = storeWith(pieces),
    compute: CoroutineDispatcher = Dispatchers.Unconfined,
  ) {
    val rack = sharedRack(store)
    val compiled = MutableSharedFlow<CompiledDesign?>(replay = 1).also { it.tryEmit(a) }
    val profile = MutableStateFlow(ShopProfile())
    val lumber = BoardLumber(rack, compiled, profile, compute)

    fun ready(): BoardLumberState = assertNotNull(lumber.state.value)
  }

  @Test
  fun anOffcutAndALongBoardShareTheWalnut() {
    val state = Board().ready()

    assertSame(a, state.compiled)
    assertEquals(
      listOf("wal9" to 1, "wal14" to 3),
      state.plan.pieces.map { p -> p.piece.id to p.sections.sumOf { it.strips.size } },
    )
    assertEquals(inch(26, 7, 8), state.leftovers.getValue("wal14").end?.length)
    assertEquals(inch(0, 7, 8), state.leftovers.getValue("wal9").end?.length)
    assertEquals(listOf("hard-maple"), state.shopping.lines.map { it.lumber.speciesId })
  }

  @Test
  fun aPieceRemovedFromTheRackPlansAgain() {
    val board = Board()

    board.rack.update { it.remove("wal9", RemovalReason.USED, "", 42L) }

    val state = board.ready()
    assertEquals(listOf("wal14"), state.plan.pieces.map { it.piece.id })
    assertEquals(setOf("wal14"), state.leftovers.keys)
    assertEquals(listOf("wal14"), state.pieces.map { it.id })
  }

  @Test
  fun aWiderKerfPlansAgain() {
    val board = Board()

    board.profile.value = ShopProfile(kerf = inch(0, 1, 4))

    val state = board.ready()
    assertEquals(inch(0, 1, 4), state.profile.kerf)
    assertEquals(inch(26, 3, 4), state.leftovers.getValue("wal14").end?.length)
  }

  @Test
  fun anotherDesignPlansAgainAndNoneHasNoPlan() {
    val board = Board()
    val b = PreviewExamples.compile(PreviewExamples.b)

    board.compiled.tryEmit(b)
    assertSame(b, board.ready().compiled)

    board.compiled.tryEmit(null)
    assertNull(board.lumber.state.value)
  }

  @Test
  fun theSameCompileDoesNotPlanAgain() {
    val board = Board()
    val before = board.ready()

    board.compiled.tryEmit(a)

    assertSame(before, board.ready())
  }

  /** The screen looks for its own compile, and one equal to it is not it. */
  @Test
  fun aCompileEqualToTheLastIsStillFollowed() {
    val board = Board()
    val again = PreviewExamples.compile(PreviewExamples.a)
    assertEquals(a, again)
    assertNotSame(a, again)

    board.compiled.tryEmit(again)

    assertSame(again, board.ready().compiled)
  }

  @Test
  fun aRackThatIsLockedHasNoPlan() {
    for (locked in listOf(RackLoad.Newer, RackLoad.Unreadable("rack.json"))) {
      assertNull(Board(store = FakeWorkspaceStore(rack = locked)).lumber.state.value)
    }
  }

  @Test
  fun planningWaitsForItsDispatcher() {
    val scheduler = TestCoroutineScheduler()
    val board = Board(compute = StandardTestDispatcher(scheduler))
    assertNull(board.lumber.state.value)

    scheduler.runCurrent()

    assertEquals(2, board.ready().plan.pieces.size)
  }
}
