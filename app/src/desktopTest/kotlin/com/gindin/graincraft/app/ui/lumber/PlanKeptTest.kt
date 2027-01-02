package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.LengthUnit
import com.gindin.graincraft.core.units.UnitFormatter
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** How long a board keeps its plan after a change, in virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlanKeptTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  /** Taking the plan away for a moment would make the screen jump at every change. */
  @Test
  fun aChangePlannedAtOnceKeepsThePlanUntilTheNewOneIsThere() {
    val changes =
      listOf<(PlannedBoard) -> Unit>(
        { it.rack.update { rack -> rack.remove("wal9", RemovalReason.USED, "", 42L) } },
        { it.profile.value = ShopProfile(kerf = inch(0, 1, 4)) },
        { it.formatter.value = UnitFormatter(LengthUnit.MILLIMETRE, FractionPrecision.SIXTEENTH) },
      )
    for ((i, change) in changes.withIndex()) {
      val quick = SearchedBoard(each = 332 / 4)
      quick.after(5_000)
      val before = quick.board.ready()
      quick.shown.clear()

      change(quick.board)
      quick.after(5_000)

      assertNotEquals(before, quick.board.ready(), "change $i")
      assertEquals(listOf(quick.board.ready()), quick.shown.map { it.first }, "change $i")
    }
  }

  @Test
  fun aChangeThatTakesLongerKeepsThePlanForAThirdOfASecond() {
    val long = SearchedBoard(each = 1)
    long.after(5_000)
    val before = long.board.ready()

    long.each = 450
    long.board.profile.value = ShopProfile(kerf = inch(0, 1, 4))
    long.after(332)
    assertEquals(before, long.board.lumber.state.value)
    long.after(1)
    assertEquals(
      SearchedBoard.pieces[0].label,
      assertIs<CheckingLumber>(long.board.lumber.state.value).trying,
    )
  }

  /** Such as one that waits for another caller's search, which names its next piece only later. */
  @Test
  fun aSearchThatNamesNothingYetKeepsThePlanNoLonger() {
    val long = SearchedBoard(each = 1)
    long.after(5_000)

    long.silent = 500
    long.each = 450
    long.board.profile.value = ShopProfile(kerf = inch(0, 1, 4))
    long.after(333)
    assertNull(assertIs<CheckingLumber>(long.board.lumber.state.value).trying)
    long.after(500 - 333)
    assertEquals(
      SearchedBoard.pieces[0].label,
      assertIs<CheckingLumber>(long.board.lumber.state.value).trying,
    )
  }

  @Test
  fun thePlanOfAnotherCompileIsNotKept() {
    val quick = SearchedBoard(each = 332 / 4)
    quick.after(5_000)
    val b = PreviewExamples.compile(PreviewExamples.b)

    quick.board.compiled.tryEmit(b)
    quick.after(0)

    val state = assertIs<CheckingLumber>(quick.board.lumber.state.value)
    assertEquals(b, state.compiled)
  }
}
