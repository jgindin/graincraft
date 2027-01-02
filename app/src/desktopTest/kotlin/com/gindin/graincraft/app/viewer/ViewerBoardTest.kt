package com.gindin.graincraft.app.viewer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.IntSize
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.platform.PrintResult
import com.gindin.graincraft.app.ui.library.awaitLumber
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.inRack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A board opened from the designs, on a phone and beside them on a tablet. */
@OptIn(ExperimentalTestApi::class)
class ViewerBoardTest {
  @Test
  fun onAPhoneABoardReplacesTheListAndBackReturnsToIt() =
    viewer(PHONE) { device ->
      onNodeWithText("Choose a design").assertDoesNotExist()
      tap("design-card-oak")
      onNodeWithTag("board-name").assertTextEquals("Oak stripes")
      onNodeWithTag("screen-designs").assertDoesNotExist()

      tap("board-back")
      onNodeWithTag("screen-designs").assertIsDisplayed()

      tap("design-card-walnut")
      onNodeWithTag("board-name").assertTextEquals("Walnut and maple")
      device.pressBack()
      waitForIdle()
      onNodeWithTag("screen-designs").assertIsDisplayed()
      onNodeWithTag("screen-board").assertDoesNotExist()
    }

  @Test
  fun onATabletTheBoardIsBesideTheListWithNoBackButton() =
    viewer(TABLET) {
      onNodeWithText("Choose a design").assertIsDisplayed()
      for ((id, name) in listOf("oak" to "Oak stripes", "walnut" to "Walnut and maple")) {
        tap("design-card-$id")
        onNodeWithTag("board-name").assertTextEquals(name)
        assertTrue(bounds("library-grid").right <= bounds("screen-board").left)
        onNodeWithTag("board-back").assertDoesNotExist()
      }
      onNodeWithText("Choose a design").assertDoesNotExist()
    }

  @Test
  fun aPlannedPieceStaysOpenWhileTheRackShows() {
    val platform = platformWithBoards()
    platform.store.rack = RackLoad.Ready(Rack(PlanLumber.w))
    viewer(PHONE, platform) {
      tap("design-card-walnut")
      tap("tab-lumber")
      tap("plan-piece-wal14")
      onNodeWithTag("plan-cuts-wal14").assertExists()

      tap("nav-lumber")
      onNodeWithTag("plan-cuts-wal14").assertDoesNotExist()
      tap("nav-designs")
      onNodeWithTag("plan-cuts-wal14").assertExists()
    }
  }

  /** The phone only looks at designs, but it may change the lumber. */
  @Test
  fun aBoardIsStartedAndStoppedOnThePhoneWithoutSavingTheDesign() {
    val platform = platformWithBoards()
    platform.store.rack = RackLoad.Ready(Rack(PlanLumber.w))
    viewer(PHONE, platform) {
      tap("design-card-walnut")
      tap("tab-lumber")
      tap("board-start")
      onNodeWithTag("form-screen").assertExists()
      tap("start-piece-wal9")
      tap("start-confirm")
      onNodeWithTag("board-menu").assertExists()
      val saved = platform.store.savedRacks.last()
      assertEquals(listOf("walnut"), saved.builds.map { it.designId })
      assertEquals(setOf("wal14"), saved.claims().keys)

      tap("board-menu")
      tap("board-stop")
      tap("board-stop-confirm")
      onNodeWithTag("board-start").assertExists()
      assertEquals(emptyList(), platform.store.savedRacks.last().builds)
      assertEquals(emptyList(), platform.store.savedDesigns)
    }
  }

  @Test
  fun aBoardIsMadeFromStartToBuiltOnThePhone() {
    val platform = platformWithBoards()
    platform.store.rack = RackLoad.Ready(Rack(PlanLumber.w))
    viewer(PHONE, platform, turns = false) {
      tap("design-card-walnut")
      tap("tab-lumber")
      tap("board-start")
      tap("start-confirm")
      onNodeWithTag("plan-record-wal14").performScrollTo()
      tap("plan-record-wal14")
      onNodeWithTag("form-screen").assertExists()
      onNodeWithTag("cut-strip-4").performScrollTo().assertIsDisplayed()
      tap("cut-save")
      onNodeWithTag("plan-piece-wal14-cut-1").assertExists()

      onNodeWithTag("board-menu").performScrollTo()
      tap("board-menu")
      tap("board-mark-built")
      tap("built-record-wal9")
      tap("cut-save")
      tap("built-confirm")
      onNodeWithTag("board-start").assertExists()
      val saved = platform.store.savedRacks.last()
      assertEquals(listOf("WAL 14", "WAL 14.1"), saved.inRack().map { it.label.toString() })
      assertEquals(platform.nowMillis, saved.builds.single().builtAtMillis)
      assertEquals(emptyList(), platform.store.savedDesigns)

      tap("board-back")
      awaitLumber("walnut")
      onNodeWithTag("design-lumber-walnut", useUnmergedTree = true)
        .assertTextEquals("Built 2023-11-14")
    }
  }

  @Test
  fun aSecondBoardShowsItsOwnPlan() {
    val platform = platformWithBoards()
    platform.store.rack = RackLoad.Ready(Rack(PlanLumber.w + PlanLumber.oak1))
    viewer(TABLET, platform) {
      tap("design-card-walnut")
      tap("tab-lumber")
      onNodeWithTag("plan-piece-wal14").assertExists()

      tap("design-card-oak")
      tap("tab-lumber")
      onNodeWithTag("plan-piece-oak1").assertExists()
      onNodeWithTag("plan-piece-wal14").assertDoesNotExist()
    }
  }

  @Test
  fun sideBySideStartsAt840Wide() {
    viewer(IntSize(840, 1000)) { onNodeWithText("Choose a design").assertIsDisplayed() }
    viewer(IntSize(839, 1000)) { onNodeWithText("Choose a design").assertDoesNotExist() }
  }

  @Test
  fun aBoardWaitsAsItWasWhileAnotherDestinationShows() =
    viewer(PHONE) {
      tap("design-card-oak")
      tap("tab-lumber")
      tap("nav-woods")
      onNodeWithTag("screen-board").assertDoesNotExist()
      tap("nav-designs")
      onNodeWithTag("tab-lumber").assertIsSelected()
      tap("nav-designs")
      onNodeWithTag("screen-designs").assertIsDisplayed()
    }

  @Test
  fun boardStaysOpenWhenTheWindowChangesShape() {
    // Every tab, as each lays its contents out again in the new shape.
    for (tab in listOf("preview", "build", "lumber", "issues")) {
      viewer(TABLET) { device ->
        tap("design-card-oak")
        tap("tab-$tab")
        device.size = IntSize(TABLET.height, TABLET.width)
        waitForIdle()
        onNodeWithTag("screen-designs").assertDoesNotExist()
        onNodeWithTag("board-name").assertTextEquals("Oak stripes")
        onNodeWithTag("tab-$tab").assertIsSelected()
        device.size = TABLET
        waitForIdle()
        onNodeWithTag("screen-designs").assertIsDisplayed()
        onNodeWithTag("tab-$tab").assertIsSelected()
      }
    }
  }

  @Test
  fun aBoardWhoseFileIsGoneReturnsToTheList() {
    val platform = platformWithBoards()
    viewer(PHONE, platform) {
      platform.store.designs.remove("oak")
      tap("design-card-oak")
      onNodeWithTag("screen-designs").assertIsDisplayed()
      onNodeWithTag("design-card-oak").assertDoesNotExist()
      onNodeWithTag("design-card-walnut").assertIsDisplayed()
    }
  }

  @Test
  fun printSendsTheOpenBoardAndSaysWhyItFailed() {
    val printer = FakePrinter().apply { screen.complete(PrintResult.Failed("No printer")) }
    viewer(PHONE, printer = printer) {
      tap("design-card-oak")
      tap("board-print")
      waitUntil { printer.jobs.isNotEmpty() }
      assertEquals(listOf("Oak stripes"), printer.jobs.map { it.first })
      waitUntil {
        onAllNodesWithText("Couldn't print: No printer").fetchSemanticsNodes().isNotEmpty()
      }
    }
  }
}
