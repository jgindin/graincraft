package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.stockPiece
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.editor.openInApp
import com.gindin.graincraft.app.ui.editor.withEditor
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.viewer.FakePrinter
import com.gindin.graincraft.app.viewer.PHONE
import com.gindin.graincraft.app.viewer.open
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.app.viewer.viewer
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.units.sum
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking

/** What the screens say while a board is being planned, and that the whole app plans it once. */
@OptIn(ExperimentalTestApi::class)
class CheckingOnScreenTest {
  private fun ComposeUiTest.awaitChecking(name: String) {
    awaitUntil { onAllNodesWithText("Checking $name").fetchSemanticsNodes().isNotEmpty() }
    onNodeWithTag("lumber-checking").assertTextEquals("Checking $name")
  }

  @Test
  fun theLumberTabNamesEachPieceAndThenShowsThePlan() {
    val search = HeldSearch()
    runDesktopComposeUiTest(1400, 900) {
      withEditor(PreviewExamples.a, pieces = PlanLumber.w, planner = search.planner) {
        onNodeWithTag("tab-lumber").performClick()
        awaitChecking("WAL 9")
        onNodeWithText("From your lumber").assertDoesNotExist()
        search.goOn()
        awaitChecking("WAL 14")
        search.goOn()
        awaitTag("plan-piece-wal9")
        onNodeWithTag("lumber-checking").assertDoesNotExist()
      }
    }
  }

  /** The guide can be read meanwhile, but it says that it may yet name pieces. */
  @Test
  fun theBuildTabNamesNoPiecesUntilThePlanIsThere() {
    val search = HeldSearch()
    runDesktopComposeUiTest(1400, 900) {
      withEditor(PreviewExamples.a, pieces = PlanLumber.w, planner = search.planner) {
        awaitChecking("WAL 9")
        onNodeWithTag("stage-1").assertExists()
        val named = { onAllNodesWithText("from WAL", substring = true).fetchSemanticsNodes().size }
        assertEquals(0, named())
        search.goOn(2)
        awaitUntil { named() > 0 }
        onNodeWithTag("lumber-checking").assertDoesNotExist()
      }
    }
  }

  private fun platform(search: HeldSearch) =
    FakePlatform(planner = search.planner).apply {
      store.rack = RackLoad.Ready(Rack(PlanLumber.w))
      store.designs["a"] = PreviewExamples.a.copy(id = "a")
    }

  /** The library begins the search, the open board goes on with it, and the packet needs none. */
  @Test
  fun theDesktopAppSearchesForABoardOnce() {
    val search = HeldSearch(unused = "wal9")
    val platform = platform(search)
    runDesktopComposeUiTest(1400, 900) {
      openInApp(platform)
      onNodeWithTag("tab-lumber").performClick()
      search.goOn()
      awaitChecking("WAL 14")
      search.goOn()
      awaitTag("plan-piece-wal14")
      onNodeWithTag("plan-piece-wal9").assertDoesNotExist()
      onNodeWithTag("editor-export").performClick()
      awaitUntil { platform.dialogs.saves.isNotEmpty() }
      assertIsThatPlan(platform.dialogs.saves.single().contents)
      assertEquals(1, search.searches)
    }
  }

  @Test
  fun theAndroidAppSaysTheSameAndSearchesOnce() {
    val search = HeldSearch(unused = "wal9")
    val printer = FakePrinter()
    viewer(PHONE, platform(search), printer) {
      awaitUntil { search.searches == 1 }
      tap("design-card-a")
      open("lumber")
      search.goOn()
      awaitChecking("WAL 14")
      search.goOn()
      awaitTag("plan-piece-wal14")
      onNodeWithTag("plan-piece-wal9").assertDoesNotExist()
      tap("board-print")
      awaitUntil { printer.jobs.isNotEmpty() }
      assertIsThatPlan(printer.jobs.single().second)
      assertEquals(1, search.searches)
    }
  }

  private fun assertIsThatPlan(packet: String) {
    assertTrue("WAL 14" in packet)
    assertFalse("WAL 9" in packet)
  }

  /** The real search on real threads: a board of 16 widths of walnut from a pile of it. */
  @Test
  fun aBoardThatIsHardToPlanShowsMoreThanOneName() = runBlocking {
    val strips = List(16) { Strip("black-walnut", inch(0, 8 + 2 * it, 16)) }
    val size = Dimensions(inch(18), strips.map { it.width }.sum(), inch(1, 1, 4))
    val design =
      PreviewExamples.a.copy(
        finished = size,
        grainMode = GrainMode.EDGE_GRAIN,
        pattern = PatternSpec.Stripes(strips),
      )
    val random = Random(1)
    val pile =
      List(30) { n ->
        val piece =
          PieceSize(
            PieceThickness.Rough(Nominal.EIGHT_QUARTER),
            inch(0, random.nextInt(40, 128), 16),
            inch(random.nextInt(20, 70)),
          )
        stockPiece("w$n", "WAL ${n + 1}", "black-walnut", piece)
      }
    val scope = CoroutineScope(Dispatchers.Default)
    val board =
      PlannedBoard(
        PreviewExamples.compile(design),
        storeWith(pile),
        Dispatchers.Default,
        scope = scope,
      )
    val shown = board.lumber.state.takeWhile { it !is BoardLumberState }.toList()
    scope.cancel()
    val names = shown.mapNotNull { (it as? CheckingLumber)?.trying }
    assertTrue(names.distinct().size > 1, "$names")
  }
}
