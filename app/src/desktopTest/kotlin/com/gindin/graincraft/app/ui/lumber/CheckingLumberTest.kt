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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** What is said while a board is being planned. Time is virtual, so nothing here races. */
@OptIn(ExperimentalCoroutinesApi::class)
class CheckingLumberTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val pieces = SearchedBoard.pieces

  @Test
  fun aLongSearchNamesThePieceBeingTriedUntilThePlanIsThere() {
    val long = SearchedBoard(each = 450)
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
    val long = SearchedBoard(each = 3, rounds = 200)
    long.after(2_400 - 1)
    // At 333 ms, and every 400 ms from there.
    assertEquals(6, long.names().size)
    assertTrue(long.names().distinct().size > 1)
  }

  @Test
  fun aQuickPlanComesWithoutAWord() {
    val quick = SearchedBoard(each = 332 / 4)
    quick.after(5_000)
    assertEquals(emptyList(), quick.names())
    assertTrue(quick.board.ready().plan.pieces.isNotEmpty())
  }

  @Test
  fun anEmptyRackIsNotChecked() {
    val none = SearchedBoard(each = 450, rack = false)
    none.after(5_000)
    assertEquals(emptyList(), none.names())
    assertTrue(none.shown.all { (state) -> state.beside(a) == null })
  }

  @Test
  fun aChangeStopsTheSearchAndStartsAnother() {
    val long = SearchedBoard(each = 450)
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
    val long = SearchedBoard(each = 450)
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
