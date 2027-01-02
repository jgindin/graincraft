package com.gindin.graincraft.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.clickAwtButton
import com.gindin.graincraft.app.testutil.typeText
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.viewer.tap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred

/** The mouse's back and forward buttons, and Alt with the arrows, in the running app. */
@OptIn(ExperimentalTestApi::class)
class BackAndForwardTest {
  @Test
  fun backAndForwardGoThroughThePlacesInTheOrderVisited() =
    inApp(FakePlatform(storeWith(PlanLumber.w))) {
      tap("tab-lumber")
      awaitTag("plan-piece-wal14")
      tap("editor-back")
      open("oak")
      tap("rail-woods")

      mouse(BACK)
      awaitEditorOf("Oak stripes")
      mouse(BACK)
      awaitTag("screen-designs")
      mouse(BACK)
      awaitEditorOf("Example")
      onNodeWithTag("tab-lumber").assertIsSelected()
      mouse(BACK)
      awaitTag("screen-designs")
      // The first place.
      mouse(BACK)
      onNodeWithTag("screen-designs").assertExists()

      mouse(FORWARD)
      awaitEditorOf("Example")
      mouse(FORWARD)
      awaitTag("screen-designs")
      mouse(FORWARD)
      awaitEditorOf("Oak stripes")
      mouse(FORWARD)
      awaitTag("screen-woods")
      mouse(FORWARD)
      onNodeWithTag("screen-woods").assertExists()

      mouse(BACK)
      awaitEditorOf("Oak stripes")
      tap("rail-shop")
      awaitTag("screen-shop")
      mouse(FORWARD)
      onNodeWithTag("screen-shop").assertExists()
      mouse(BACK)
      awaitEditorOf("Oak stripes")
    }

  @Test
  fun aDoubleClickWhileSavingGoesBackOnceAndSavesOnce() = inApp { platform ->
    tap("editor-back")
    tap("rail-lumber")
    tap("rail-designs")
    open("a")
    onNodeWithTag("dim-width").performTextReplacement("14")
    val gate = CompletableDeferred<Unit>()
    platform.store.designSaveGate = gate
    mouse(BACK)
    mouse(BACK)
    onNodeWithTag("screen-editor").assertExists()
    gate.complete(Unit)
    awaitTag("screen-designs")
    waitForIdle()
    onNodeWithTag("screen-designs").assertExists()
    assertEquals(listOf(inch(14)), platform.store.savedDesigns.map { it.finished.width })
  }

  @Test
  fun noShortcutLeavesOrClearsAnOpenDialog() {
    val controller = AppController()
    inApp(controller = controller) {
      tap("editor-back")
      tap("library-new")
      onNodeWithTag("new-name").performTextReplacement("Half typed")
      mouse(BACK, at = "new-name")
      mouse(BACK, at = "rail-shop") // on the scrim
      // The window sees keys before the dialog does.
      for (action in listOf(AppAction.BACK, AppAction.FIND_WOOD, AppAction.NEW_DESIGN)) {
        runOnIdle { controller.perform(action) }
      }
      waitForIdle()
      onNodeWithTag("new-name").assertTextContains("Half typed")
      onNodeWithTag("screen-designs").assertExists()

      tap("new-cancel")
      mouse(BACK)
      awaitEditorOf("Example")
    }
  }

  @Test
  fun noShortcutLeavesADesignWithAMenuOpen() {
    val controller = AppController()
    inApp(controller = controller) {
      tap("checker-a")
      awaitTag("checker-a-search")
      for (action in listOf(AppAction.BACK, AppAction.FIND_WOOD, AppAction.NEW_DESIGN)) {
        runOnIdle { controller.perform(action) }
      }
      waitForIdle()
      onNodeWithTag("screen-editor").assertExists()
      mouse(BACK)
      onNodeWithTag("screen-editor").assertExists()
    }
  }

  @Test
  fun newDesignForgetsTheOpenOneButBackFindsIt() {
    val controller = AppController()
    inApp(controller = controller) {
      runOnIdle { controller.perform(AppAction.NEW_DESIGN) }
      awaitTag("new-name")
      tap("new-cancel")
      tap("rail-woods")
      tap("rail-designs")
      onNodeWithTag("screen-designs").assertExists()
      repeat(3) { mouse(BACK) }
      awaitEditorOf("Example")
    }
  }

  @Test
  fun whatIsTypedInTheShopIsKeptGoingBack() = inApp { platform ->
    tap("rail-shop")
    onNodeWithTag("shop-kerf").performScrollTo().typeText("3/16")
    mouse(BACK)
    awaitEditorOf("Example")
    awaitUntil { platform.store.shopProfile.kerf == inch(0, 3, 16) }
  }

  /** Such as a stroke being painted, whose canvas would go. */
  @Test
  fun backDoesNothingWhileTheMouseIsDragging() = inApp {
    clickAwtButton(BACK, at = "rail-shop", dragging = true)
    onNodeWithTag("screen-editor").assertExists()
  }

  @Test
  fun altWithAnArrowGoesBackAndForward() = inApp {
    tap("rail-woods")
    onNodeWithTag("woods-search").alt(Key.DirectionLeft)
    awaitEditorOf("Example")
    onNodeWithTag("dim-width").alt(Key.DirectionRight)
    awaitTag("screen-woods")
  }
}

@OptIn(ExperimentalTestApi::class)
private fun SemanticsNodeInteraction.alt(key: Key) =
  requestFocus().performKeyInput { withKeyDown(Key.AltLeft) { pressKey(key) } }
