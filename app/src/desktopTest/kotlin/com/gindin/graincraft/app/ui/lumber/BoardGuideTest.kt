package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.ui.editor.customWood
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.guide.plainText
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.LengthUnit
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** The build guide that names the pieces follows everything its text is made from. */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardGuideTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private val a = PreviewExamples.compile(PreviewExamples.a)

  private fun BoardLumberState.milling(): String = guide.stages.first().steps.single().plainText()

  @Test
  fun theGuideNamesThePiecesAndTheCompiledDesignStaysTheScreens() {
    val state = PlannedBoard(a).ready()

    assertSame(a, state.compiled)
    assertTrue(
      """Crosscut 23" from WAL 14, plane to 1-9/16", then rip to 1-1/2".""" in state.milling(),
      state.milling(),
    )
    assertEquals(a.stages.drop(1), state.guide.stages.drop(1))
  }

  @Test
  fun theGuideFollowsTheUnits() {
    val board = PlannedBoard(a)

    board.formatter.value = UnitFormatter(LengthUnit.MILLIMETRE, FractionPrecision.SIXTEENTH)

    val milling = board.ready().milling()
    assertTrue(
      "Crosscut 584.2 mm from WAL 14, plane to 39.7 mm, then rip to 38.1 mm." in milling,
      milling,
    )
  }

  /** A design can be open before the woods it uses are read. */
  @Test
  fun theGuideFollowsTheWoods() {
    val board = PlannedBoard(a)
    val walnut = customWood("custom-1")
    val parts =
      a.cutList.map { if (it.speciesId == "hard-maple") it.copy(speciesId = walnut.id) else it }
    board.compiled.tryEmit(a.copy(cutList = parts))
    assertTrue("Wood: custom-1" in board.ready().milling())

    board.woods.value = Woods(listOf(walnut))

    assertTrue("Wood: Mystery custom-1" in board.ready().milling())
  }

  @Test
  fun withNoPieceTheGuideIsTheDesigns() {
    assertSame(a, PlannedBoard(a, storeWith(emptyList())).ready().guide)
    assertSame(a, PlannedBoard(a, storeWith(listOf(PlanLumber.wal20))).ready().guide)
  }
}
