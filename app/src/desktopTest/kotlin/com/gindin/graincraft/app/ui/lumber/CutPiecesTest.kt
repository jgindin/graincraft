package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.PlanSection
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.leftoversOf
import kotlin.test.Test
import kotlin.test.assertEquals

/** A piece that is cut, twice even, and that gives the board a strip yet. */
@OptIn(ExperimentalTestApi::class)
class CutPiecesTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)

  /** Of three strips one was spoiled, another cut gave only that one and it was spoiled again. */
  private val lumber =
    lumberFor(a, storeWith(PlanLumber.w)).let { state ->
      val fourteen = state.plan.pieces.single { it.piece.id == "wal14" }
      val last = fourteen.gives.last()
      val rest = fourteen.copy(sections = listOf(PlanSection(inch(23), listOf(last))))
      val spoiled = setOf(last.stripId)
      val cut = fourteen.copy(cut = true, strips = state.plan.strips, notHeld = spoiled)
      val again = rest.copy(cut = true, strips = state.plan.strips, notHeld = spoiled)
      val plan = state.plan.copy(pieces = listOf(cut, again, rest))
      BoardLumberState(
        a,
        a,
        state.profile,
        state.pieces,
        plan,
        Rack(PlanLumber.w).leftoversOf(plan, ShopProfile()),
        state.shopping,
      )
    }

  @Test
  fun eachCutHasACardOfItsOwn() =
    runDesktopComposeUiTest(1600, 1200) {
      setContent { LumberTabHost(a, lumber) }
      onNodeWithTag("plan-piece-wal14-cut-1").assertTextEquals("WAL 14", "2 strips, cut")
      onNodeWithTag("plan-piece-wal14-cut-2").assertTextEquals("WAL 14", "Cut")
      onNodeWithTag("plan-piece-wal14").assertTextEquals("WAL 14", "1 strip")

      onNodeWithTag("plan-piece-wal14").performClick()
      onNodeWithTag("plan-cuts-wal14").assertExists()
      onNodeWithTag("plan-cuts-wal14-cut-1").assertDoesNotExist()
      onNodeWithText("Rip 1 strip", substring = true).assertExists()
      onNodeWithText("Leaves", substring = true).assertExists()
    }

  @Test
  fun aCutThatIsMadeIsDrawnWithNothingToDo() =
    runDesktopComposeUiTest(1600, 1200) {
      setContent { LumberTabHost(a, lumber) }
      onNodeWithTag("plan-piece-wal14-cut-1").performClick()
      onNodeWithTag("plan-cuts-wal14-cut-1").assertExists()
      onNodeWithTag("diagram-canvas").assertExists()
      for (text in listOf("1.", "Leaves", "Size:", "Where:", "Rip")) {
        val found = onAllNodesWithText(text, substring = true).fetchSemanticsNodes()
        assertEquals(0, found.size, text)
      }
    }
}
