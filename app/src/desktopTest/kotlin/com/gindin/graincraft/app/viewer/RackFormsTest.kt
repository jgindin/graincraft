package com.gindin.graincraft.app.viewer

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.IntSize
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.mockupRack
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

/** The rack's forms and details, which a phone gives the whole screen. */
@OptIn(ExperimentalTestApi::class)
class RackFormsTest {
  private val store = FakeWorkspaceStore(rack = RackLoad.Ready(mockupRack()))

  private fun rack(check: ComposeUiTest.(FakeDevice) -> Unit) =
    viewer(PHONE, FakePlatform(store, registered = false)) { device ->
      tap("nav-lumber")
      tap("rack-wood-black-walnut")
      check(device)
    }

  private fun pieces() = (store.rack as RackLoad.Ready).rack.pieces

  private fun ComposeUiTest.assertFillsTheScreen() {
    val screen = bounds("form-screen")
    val device = bounds("viewer-device")
    assertTrue(screen.width >= device.width && screen.height >= device.height, "$screen")
  }

  private fun ComposeUiTest.assertCrossLeaves(cross: String, open: () -> Unit) {
    open()
    assertFillsTheScreen()
    tap(cross)
    onNodeWithTag("form-screen").assertDoesNotExist()
  }

  private fun ComposeUiTest.openPiece(action: String) {
    tap("rack-row-WAL_4")
    assertFillsTheScreen()
    tap(action)
  }

  @Test
  fun everyFormFillsAPhonesScreenAndItsCrossLeavesTheRackAlone() = rack {
    val before = pieces()
    assertCrossLeaves("piece-cancel") { tap("rack-add") }
    assertCrossLeaves("check-close") { tap("rack-check") }
    assertCrossLeaves("piece-cancel") { openPiece("piece-edit") }
    assertCrossLeaves("cut-cancel") { openPiece("piece-cut") }
    assertEquals(before, pieces())
  }

  @Test
  fun aFormsButtonsStayBelowItsFields() = rack {
    tap("rack-add")
    onNodeWithTag("piece-add").assertIsDisplayed()
    onNodeWithTag("piece-note").performScrollTo()
    assertTrue(bounds("piece-note").bottom <= bounds("piece-add").top)
  }

  @Test
  fun aPieceCanBeEditedOnAPhone() = rack {
    openPiece("piece-edit")
    onNodeWithTag("piece-note").performScrollTo().performTextReplacement("Knot at one end")
    tap("piece-save")
    onNodeWithTag("form-screen").assertDoesNotExist()
    assertEquals("Knot at one end", pieces().single { it.label.toString() == "WAL 4" }.note)
  }

  @Test
  fun saveTakesALengthThatIsStillBeingTyped() = rack {
    openPiece("piece-edit")
    onNodeWithTag("piece-length").performScrollTo().performTextReplacement("44")
    tap("piece-save")
    assertEquals(Length.inches(44), pieces().single { it.label.toString() == "WAL 4" }.size.length)
  }

  @Test
  fun addIsReadyWhileTheLastSizeIsStillBeingTyped() = rack {
    tap("rack-add")
    tap("piece-wood")
    tap("piece-wood-black-walnut")
    onNodeWithTag("piece-width").performTextReplacement("5")
    onNodeWithTag("piece-length").performTextReplacement("30")
    onNodeWithTag("piece-add").assertIsEnabled()
  }

  @Test
  fun turningTheDeviceKeepsAHalfFilledForm() = rack { device ->
    tap("rack-add")
    onNodeWithTag("piece-note").performScrollTo().performTextReplacement("Half typed")
    device.size = IntSize(PHONE.height, PHONE.width)
    waitForIdle()
    onNodeWithTag("form-screen").assertDoesNotExist()
    onNodeWithTag("piece-note").performScrollTo().assertTextContains("Half typed")
  }
}

/** A piece's details beside the list, where the window has room for both. */
@OptIn(ExperimentalTestApi::class)
class RackPaneTest {
  private val store = FakeWorkspaceStore(rack = RackLoad.Ready(mockupRack()))

  private fun rack(size: IntSize, check: ComposeUiTest.() -> Unit) =
    viewer(size, FakePlatform(store, registered = false)) {
      tap("nav-lumber")
      tap("rack-wood-black-walnut")
      check()
    }

  @Test
  fun onATabletAPieceIsBesideTheListAndStaysThereAfterAnEdit() =
    rack(TABLET) {
      onNodeWithTag("piece-none").assertTextEquals("Choose a piece")
      tap("rack-row-WAL_4")
      onNode(isDialog()).assertDoesNotExist()
      assertTrue(bounds("rack-list").right <= bounds("piece-pane").left)
      tap("piece-edit")
      onNode(isDialog()).assertExists()
      onNodeWithTag("piece-note").performScrollTo().performTextReplacement("Knot at one end")
      tap("piece-save")
      onNodeWithText("Note: Knot at one end").assertIsDisplayed()
      onNode(hasTestTag("piece-close")).assertDoesNotExist()
    }

  @Test
  fun thePaneStartsWhereTwoPanesFit() {
    rack(IntSize(840, 1000)) { onNodeWithTag("piece-pane").assertIsDisplayed() }
    rack(IntSize(839, 1000)) { onNodeWithTag("piece-pane").assertDoesNotExist() }
  }
}

/** The viewer's rack outlives the Lumber screen, which is gone once it is left. */
@OptIn(ExperimentalTestApi::class)
class RackLeftScreenTest {
  private val store = FakeWorkspaceStore(rack = RackLoad.Ready(mockupRack()))

  @Test
  fun aNewPieceIsStillListedAfterLeavingLumberBeforeItIsSaved() =
    viewer(PHONE, FakePlatform(store, registered = false)) {
      store.rackSaveGate = CompletableDeferred()
      tap("nav-lumber")
      tap("rack-add")
      tap("piece-wood")
      tap("piece-wood-black-walnut")
      onNodeWithTag("piece-width").performTextReplacement("5")
      onNodeWithTag("piece-length").performTextReplacement("30")
      tap("piece-add")

      tap("nav-designs")
      tap("nav-lumber")
      tap("rack-wood-black-walnut")

      onNodeWithTag("rack-row-WAL_5").assertExists()
      assertTrue(store.savedRacks.isEmpty())
    }
}
