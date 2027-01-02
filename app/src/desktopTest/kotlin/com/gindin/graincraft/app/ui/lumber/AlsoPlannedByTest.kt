package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.editor.openInApp
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** The other designs that plan on a board's pieces. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class AlsoPlannedByTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)

  // Only for the test that sets it: the UI's own tests run on the real one.
  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun anotherDesignsPlanIsToldWithoutPlanningThisBoardAgain() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    val board = PlannedBoard(a)
    val before = board.ready()
    assertEquals(emptyMap(), before.alsoPlannedBy)

    board.others.value = mapOf("wal14" to listOf("Second"))

    val after = board.ready()
    assertEquals(listOf("Second"), after.alsoPlannedBy["wal14"])
    assertSame(a, after.compiled)
    assertSame(before.plan, after.plan)
    assertSame(before.guide, after.guide)
  }

  @Test
  fun anOpenPieceSaysWhichOtherDesignsPlanOnIt() =
    runDesktopComposeUiTest(1600, 1200) {
      val planned = lumberFor(a, storeWith(PlanLumber.w))
      var others by mutableStateOf(listOf("Cherry checkerboard"))
      setContent { LumberTabHost(a, planned.with(alsoPlannedBy = mapOf("wal14" to others))) }
      val one = "Cherry checkerboard also plans on this piece."
      onNodeWithText(one).assertDoesNotExist()
      onNodeWithTag("plan-piece-wal14").performClick()
      onNodeWithTag("plan-piece-wal9").performClick()
      onNodeWithText(one).assertExists()
      onAllNodesWithText("on this piece.", substring = true).assertCountEquals(1)

      others = listOf("First", "Second")
      onNodeWithText("First and Second also plan on this piece.").assertExists()
      others = listOf("First", "Second", "Third")
      onNodeWithText("First, Second and Third also plan on this piece.").assertExists()
    }

  @Test
  fun inTheAppAnOpenPieceNamesTheOtherDesign() =
    runDesktopComposeUiTest(1400, 900) {
      val platform = FakePlatform(storeWith(PlanLumber.w))
      platform.store.designs["b"] = PreviewExamples.a.copy(id = "b", name = "Cherry checkerboard")
      openInApp(platform)
      onNodeWithTag("tab-lumber").performClick()
      awaitTag("plan-piece-wal14")
      onNodeWithTag("plan-piece-wal14").performClick()
      awaitText("Cherry checkerboard also plans on this piece.")
    }

  private fun ComposeUiTest.awaitText(text: String) = awaitUntil {
    onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
  }
}
