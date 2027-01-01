package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.core.shop.ShopProfile
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** What is said while a board is being planned. Time is virtual, so nothing here races. */
@OptIn(ExperimentalCoroutinesApi::class)
class CheckingLumberTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private val a = PreviewExamples.compile(PreviewExamples.a)
  /** In the order of the rack, which is that of the labels. */
  private val pieces = with(PlanLumber) { listOf(map1, map2, wal9, wal14) }

  /** A board whose search stays [each] milliseconds at every piece, [rounds] times over. */
  private inner class Searched(each: Long, rounds: Int = 1, rack: Boolean = true) {
    val time = TestCoroutineScheduler()
    val scope = CoroutineScope(StandardTestDispatcher(time) + Job())
    var tried = mutableListOf<String>()
    val board =
      PlannedBoard(
        a,
        storeWith(if (rack) pieces else emptyList()),
        StandardTestDispatcher(time),
        LumberPlanner(
          full = { parts, pieces, shop, trying ->
            repeat(rounds) {
              for (piece in pieces) {
                tried += piece.label.toString()
                trying(piece)
                delay(each)
              }
            }
            planWhileWanted(parts, pieces, shop) {}
          },
        ),
        scope,
      )

    /** Every state shown, with the piece that was being tried when it came. */
    val shown = mutableListOf<Pair<LumberOfBoard, String?>>()

    init {
      CoroutineScope(Dispatchers.Unconfined).launch {
        board.lumber.state.collect { state -> state?.let { shown += it to tried.lastOrNull() } }
      }
    }

    fun names() = shown.mapNotNull { (state) -> (state as? CheckingLumber)?.trying?.toString() }

    fun after(millis: Long) {
      time.advanceTimeBy(millis)
      time.runCurrent()
    }
  }

  @Test
  fun aLongSearchNamesThePieceBeingTriedUntilThePlanIsThere() {
    val long = Searched(each = 450)
    long.after(4 * 450 - 1)

    assertTrue(long.names().distinct().size > 1, "${long.names()}")
    assertEquals(pieces.map { "${it.label}" }, long.names().distinct())
    for ((state, tried) in long.shown) {
      val name = assertIs<CheckingLumber>(state).trying ?: continue
      assertEquals(tried, "$name")
    }

    long.after(1)
    assertTrue(long.board.ready().plan.pieces.isNotEmpty())
    val names = long.names().size
    long.after(5_000)
    assertEquals(names, long.names().size)
  }

  /** Far more pieces are tried than can be read: each name stays a while. */
  @Test
  fun aNameStaysLongEnoughToRead() {
    val long = Searched(each = 3, rounds = 200)
    long.after(2_400 - 1)
    // At 333 ms, and every 400 ms from there.
    assertEquals(6, long.names().size)
    assertTrue(long.names().distinct().size > 1)
  }

  @Test
  fun aQuickPlanComesWithoutAWord() {
    val quick = Searched(each = 332 / 4)
    quick.after(5_000)
    assertEquals(emptyList(), quick.names())
    assertTrue(quick.board.ready().plan.pieces.isNotEmpty())
  }

  @Test
  fun anEmptyRackIsNotChecked() {
    val none = Searched(each = 450, rack = false)
    none.after(5_000)
    assertEquals(emptyList(), none.names())
    assertTrue(none.shown.all { (state) -> state.beside(a) == null })
  }

  @Test
  fun aChangeStopsTheSearchAndStartsAnother() {
    val long = Searched(each = 450)
    long.after(500)
    assertEquals(2, long.tried.size)

    long.board.profile.value = ShopProfile(kerf = inch(0, 1, 4))
    long.after(0)
    assertEquals(3, long.tried.size)
    assertEquals(long.tried[0], long.tried[2])
    assertNull(assertIs<CheckingLumber>(long.board.lumber.state.value).trying)

    long.after(5_000)
    assertEquals(2 + pieces.size, long.tried.size)
    assertEquals(inch(0, 1, 4), long.board.ready().profile.kerf)
  }

  @Test
  fun leavingTheBoardStopsTheSearch() {
    val long = Searched(each = 450)
    long.after(500)
    long.scope.cancel()
    long.after(5_000)
    assertEquals(2, long.tried.size)
  }

  /** The board of a moment ago is never taken for the one shown. */
  @Test
  fun whatIsSaidOfAnotherCompileIsNotUsed() {
    val b = PreviewExamples.compile(PreviewExamples.b)
    val state = lumberFor(a, storeWith(pieces))
    assertEquals(state, state.beside(a))
    val beside = assertIs<CheckingLumber>(assertNotNull(state.beside(b)))
    assertNull(beside.trying)
    assertNull(lumberFor(a, storeWith(emptyList())).beside(b))
  }
}
