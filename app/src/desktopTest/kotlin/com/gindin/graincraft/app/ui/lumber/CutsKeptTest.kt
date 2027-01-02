package com.gindin.graincraft.app.ui.lumber

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.editor.EditorTab
import com.gindin.graincraft.app.ui.editor.ResultContent
import com.gindin.graincraft.app.ui.editor.allText
import com.gindin.graincraft.app.ui.editor.inchFormatter
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewHost
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.guide.StageKind
import com.gindin.graincraft.core.packet.ShopPacketExporter
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.recordCuts
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val ALL_CUT = "Strips E, F and G are already cut, from WAL 14."
private const val EARLIER = "This lumber plan is for an earlier version of the board."

private val a = PreviewExamples.compile(PreviewExamples.a)

/** The walnut strips are as they were. */
private val longerMaple = a.longer { it == "hard-maple" }
private val longer = a.longer { true }

private fun CompiledDesign.longer(which: (String) -> Boolean) =
  copy(
    cutList =
      cutList.map { if (which(it.speciesId)) it.copy(length = it.length + inch(1)) else it },
  )

/** [a]'s board with `WAL 14` used up, and `WAL 9` still to cut. */
private fun cut(spoiled: Set<Int> = emptySet()): Rack =
  Rack(PlanLumber.w)
    .started(PreviewExamples.a, "1")
    .recordCuts("1", "wal14", RecordedCuts(null, spoiled = spoiled), { "cut" }, 20)

private fun milling(guide: CompiledDesign) =
  guide.stages.single { it.kind == StageKind.MILL }.steps.toString()

private fun guide(rack: Rack, design: CompiledDesign): String {
  val state = PlannedBoard(design, storeOf(rack)).ready()
  assertTrue(state.stale)
  return milling(state.guide)
}

private suspend fun packet(rack: Rack, design: CompiledDesign): String {
  val woods = PreviewExamples.woods
  val shop = ShopProfile()
  val lumber =
    LumberPlanner().packetLumber(design, RackLoad.Ready(rack), shop, woods, inchFormatter)
  return ShopPacketExporter.html(design, woods, shop, inchFormatter, lumber)
}

/** Strips that are cut stay cut when the board they are for changes. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
class CutsKeptTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun theGuideKeepsACutThatStillServes() {
    val guide = guide(cut(), longerMaple)
    assertTrue(ALL_CUT in guide, guide)
    // The claim is of the plan from before, which nobody is to cut from.
    assertFalse("WAL 9" in guide, guide)
  }

  @Test
  fun aSpoiledStripIsMilledLikeTheRest() {
    val guide = guide(cut(spoiled = setOf(5)), longerMaple)
    assertTrue("Strips E and G are already cut, from WAL 14." in guide, guide)
    assertTrue("Black Walnut" in guide.substringAfter("already cut"), guide)
  }

  @Test
  fun aCutThatNoLongerServesIsNotNamed() {
    val state = PlannedBoard(longer, storeOf(cut())).ready()
    assertSame(longer, state.guide)
  }

  /** The strips that were of no use to the longer board are, now that it is as it was. */
  @Test
  fun aCutServesAgainWhenTheChangeIsUndone() {
    val board = PlannedBoard(a, storeOf(cut()))
    board.compiled.tryEmit(longer)
    board.lumber.planAgain()
    assertFalse(board.ready().stale)
    assertFalse("already cut" in milling(board.ready().guide))

    board.compiled.tryEmit(a)
    assertTrue(board.ready().stale)
    assertTrue("already cut, from WAL 14." in milling(board.ready().guide))
  }

  @Test
  fun thePacketKeepsTheCutsAndSendsNobodyShopping() = runTest {
    val page = packet(cut(), longerMaple)
    assertTrue(ALL_CUT in page)
    assertTrue("WAL 14 (cut)" in page)
    assertTrue(EARLIER in page)
    assertFalse("Shopping list" in page)
    assertFalse("WAL 9" in page)

    // The board holds lumber, whether any of it is cut or not.
    val uncut = packet(Rack(PlanLumber.w).started(PreviewExamples.a, "1"), longer)
    assertTrue(EARLIER in uncut)
    assertFalse("Shopping list" in uncut)
    assertFalse("WAL" in uncut)
  }

  @Test
  fun theCutListSaysWhatIsCut() =
    runDesktopComposeUiTest(1600, 1200) {
      val state = PlannedBoard(longerMaple, storeOf(cut())).ready()
      setContent { LumberTabHost(longerMaple, state) }
      onNodeWithTag("cut-2").assertTextContains("WAL 14 (cut)")
      onNodeWithTag("cut-0").assertTextContains("8/4 stock", substring = true)
    }

  /** The build guide and the cut list do so too while the rest is looked for. */
  @Test
  fun planningAgainKeepsTheCutsInSight() {
    val search = HeldSearch()
    val free = cut().let { it.copy(pieces = it.pieces + PlanLumber.map2) }
    val board = PlannedBoard(longerMaple, storeOf(free), planner = search.planner)
    board.lumber.planAgain()
    val checking = CutsWhileChecking(board)
    runDesktopComposeUiTest(1600, 1600) {
      setContent { LumberTabHost(longerMaple, checking.state) }
      onNodeWithTag("cut-2").assertTextContains("WAL 14 (cut)")
    }
    runDesktopComposeUiTest(1600, 1600) {
      setContent {
        PreviewHost {
          ResultContent(
            EditorTab.BUILD,
            CompileResult.Ok(longerMaple),
            PreviewExamples.woods,
            longerMaple,
            emptyList(),
            checking.state,
            OpenPieces(remember { mutableStateOf(emptySet()) }),
            board = null,
            Modifier.fillMaxSize(),
          )
        }
      }
      assertTrue(ALL_CUT in allText())
    }
  }

  /** Waits in real time until the board says that it is being checked. */
  private class CutsWhileChecking(board: PlannedBoard) {
    val state: CheckingLumber

    init {
      val end = System.currentTimeMillis() + 10_000
      while (board.lumber.state.value !is CheckingLumber && System.currentTimeMillis() < end) {
        Thread.sleep(20)
      }
      state = assertIs(assertNotNull(board.lumber.state.value))
      assertEquals("1", state.build?.id)
    }
  }
}
