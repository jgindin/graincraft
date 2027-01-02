package com.gindin.graincraft.app.ui.library

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.gindin.graincraft.app.App
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.started
import com.gindin.graincraft.app.ui.lumber.storeOf
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.viewer.PHONE
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.app.viewer.viewer
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.claims
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What the library says of boards that are started or built, and deleting a design that has one.
 */
@OptIn(ExperimentalTestApi::class)
class LibraryBuildsTest {
  private val first = PreviewExamples.a.copy(id = "first", name = "Walnut end grain")
  private val started = Rack(PlanLumber.w).started(first, "1")

  /** The board of [first] as it is once it is built. */
  private val built =
    started.copy(
      builds =
        started.builds.map { it.copy(pieces = emptyMap(), builtAtMillis = 1_700_000_000_000) },
    )

  /** [first], and a narrow walnut board that the lumber makes when nothing holds it. */
  private fun platform(rack: Rack) =
    FakePlatform(storeOf(rack)).apply {
      store.designs["first"] = first
      store.designs["walnut"] = walnutBoard()
    }

  @Test
  fun aBoardInProgressHoldsItsLumberFromTheOthers() =
    library(platform(started)) {
      assertBuild("first", "In progress")
      // All there is in the rack is held, and the other board still says what it lacks.
      assertLine("walnut", "Short 2.8 BF Black Walnut")
      onNodeWithTag("library-can-build").assertExists()
    }

  /** It can be built again, so it says what another would be short of, as any design does. */
  @Test
  fun aBuiltBoardSaysWhenAndWhatAnotherWouldTake() =
    library(platform(built)) {
      assertBuild("first", "Built 2023-11-14")
      assertLine("first", "Short 2.7 BF Hard Maple")
      assertLine("walnut", "You have the lumber")
    }

  private val walnut = Rack(PlanLumber.w).started(walnutBoard(), "1")

  @Test
  fun aStartedDesignIsNotOneToBuildNow() =
    library(platform(walnut)) {
      onNodeWithTag("design-lumber-walnut", useUnmergedTree = true).assertDoesNotExist()
      tap("library-can-build")
      onNodeWithTag("design-card-walnut").assertDoesNotExist()
      // Nothing is waited for before this is said.
      onNodeWithText("No design can be built from your lumber yet.").assertExists()
    }

  @Test
  fun aBuiltDesignIsOneToBuildNowWhenItsLumberIsThereAgain() {
    val done = walnut.copy(builds = walnut.builds.map { it.copy(builtAtMillis = 5) })
    library(platform(done)) {
      tap("library-can-build")
      assertBuild("walnut", "Built 1970-01-01")
      assertLine("walnut", "You have the lumber")
      onNodeWithTag("design-card-first").assertDoesNotExist()
    }
  }

  @Test
  fun deletingABoardInProgressAsksAndReleasesItsLumber() {
    val platform = platform(started)
    library(platform) {
      delete("first")
      onNodeWithText("Walnut end grain is in progress. Its lumber will be released.").assertExists()
      tap("delete-cancel")
      assertTrue(platform.store.trash.isEmpty())
      assertEquals(2, platform.rack().claims().size)

      delete("first")
      tap("delete-confirm")
      assertTrue("first" in platform.store.trash)
      assertEquals(emptyList(), platform.rack().builds)
      awaitLumber("walnut")
      assertLine("walnut", "You have the lumber")

      // Another board can have taken the lumber by now, so only the design comes back.
      tap("snackbar-undo")
      awaitLumber("first")
      assertLine("first", "Short 2.7 BF Hard Maple")
      assertEquals(emptyList(), platform.rack().builds)
    }
  }

  @Test
  fun otherDesignsAreDeletedWithoutAskingOrTouchingTheLumber() {
    val platform = platform(built)
    library(platform) {
      delete("first")
      onNodeWithText("Deleted Walnut end grain").assertExists()
      assertEquals(emptyList(), platform.store.savedRacks)
      assertEquals(1, platform.rack().builds.size)
    }
  }

  @Test
  fun aDesignThatCouldNotBeDeletedKeepsItsLumber() {
    val platform = platform(started)
    platform.store.writeFailure = IOException("disk full")
    library(platform) {
      delete("first")
      tap("delete-confirm")
      onNodeWithTag("design-card-first").assertExists()
      assertEquals(2, platform.rack().claims().size)
    }
  }

  @Test
  fun thePhonesCardsSayItToo() =
    viewer(PHONE, platform(started)) {
      awaitTag("design-card-first")
      awaitTag("design-card-walnut")
      awaitLumber("walnut")
      assertBuild("first", "In progress")
      onNodeWithTag("library-can-build").assertDoesNotExist()
    }
}

@OptIn(ExperimentalTestApi::class)
private fun library(platform: FakePlatform, check: ComposeUiTest.() -> Unit) = runComposeUiTest {
  setContent { App(platform.graph) }
  val designs = (platform.store.rack as RackLoad.Ready).rack.builds
  listOf("first", "walnut")
    .filter { id -> designs.none { it.designId == id && it.inProgress } }
    .forEach { awaitLumber(it) }
  check()
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.assertLine(id: String, text: String) {
  onNodeWithTag("design-lumber-$id", useUnmergedTree = true).assertTextEquals(text)
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.assertBuild(id: String, text: String) {
  onNodeWithTag("design-build-$id", useUnmergedTree = true).assertTextEquals(text)
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.delete(id: String) {
  tap("design-menu-$id")
  tap("menu-delete")
}

private fun FakePlatform.rack() = (store.rack as RackLoad.Ready).rack
