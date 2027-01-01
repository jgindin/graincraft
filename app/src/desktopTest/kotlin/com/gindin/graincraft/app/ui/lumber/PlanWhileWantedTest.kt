package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.stripsOf
import com.gindin.graincraft.core.units.Length
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Planning stops when nobody waits for the plan any more. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlanWhileWantedTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private val a = PreviewExamples.compile(PreviewExamples.a)

  @Test
  fun aPlanNobodyWaitsForIsGivenUp() = runTest {
    var planned = false
    launch {
      coroutineContext.cancel()
      planWhileWanted(stripsOf(a.cutList), PlanLumber.w, ShopProfile()) {}
      planned = true
    }
    runCurrent()

    assertFalse(planned)
  }

  /** The shop changes while the first plan is being made, which then never shows. */
  @Test
  fun aChangeOvertakesThePlanUnderWay() {
    val scheduler = TestCoroutineScheduler()
    val board = PlannedBoard(a, compute = StandardTestDispatcher(scheduler))
    var changed = false
    val parts =
      object : AbstractList<CutPart>() {
        override val size = a.cutList.size

        override fun get(index: Int): CutPart {
          if (!changed) {
            changed = true
            board.profile.value = ShopProfile(kerf = inch(0, 1, 4))
            scheduler.runCurrent()
          }
          return a.cutList[index]
        }
      }
    val seen = mutableListOf<Length>()
    CoroutineScope(Dispatchers.Unconfined).launch {
      board.lumber.state.collect { state ->
        (state as? BoardLumberState)?.let { seen += it.profile.kerf }
      }
    }

    board.compiled.tryEmit(a.copy(cutList = parts))
    scheduler.runCurrent()

    assertEquals(listOf(inch(0, 1, 4)), seen)
  }

  @Test
  fun planningWaitsForItsDispatcher() {
    val scheduler = TestCoroutineScheduler()
    val board = PlannedBoard(a, compute = StandardTestDispatcher(scheduler))
    assertNull(board.lumber.state.value)

    scheduler.runCurrent()

    assertEquals(2, board.ready().plan.pieces.size)
  }
}
