package com.gindin.graincraft.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.editor.allText
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.editor.textOf
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.viewer.tap
import kotlin.test.Test
import kotlin.test.assertEquals

/** Choosing Designs, or another page, finds it as it was left. */
@OptIn(ExperimentalTestApi::class)
class ReturnToDesignTest {
  @Test
  fun aLookAtTheLumberPageReturnsToTheSameTabAndPiece() =
    inApp(FakePlatform(storeWith(PlanLumber.w))) {
      tap("tab-lumber")
      awaitTag("plan-piece-wal14")
      tap("plan-piece-wal14")
      onNodeWithTag("plan-cuts-wal14").assertExists()

      tap("rail-lumber")
      awaitTag("screen-lumber")
      onNodeWithTag("screen-editor").assertDoesNotExist()

      tap("rail-designs")
      awaitTag("plan-cuts-wal14")
      onNodeWithTag("tab-lumber").assertIsSelected()
      onNodeWithTag("editor-name").assertTextContains("Example")
    }

  @Test
  fun anUnsavedEditAndItsUndoAreThereOnReturn() = inApp { platform ->
    onNodeWithTag("dim-width").performTextReplacement("14")
    tap("rail-woods")
    awaitTag("screen-woods")
    assertEquals(inch(14), platform.store.designs.getValue("a").finished.width)

    tap("rail-designs")
    awaitTag("dim-width")
    onNodeWithTag("dim-width").assertTextContains("14\"")
    onNodeWithTag("editor-undo").assertIsEnabled()
    tap("editor-undo")
    awaitUntil { textOf("dim-width").trimEnd('"') == "12" }
  }

  @Test
  fun theBackArrowForgetsTheDesign() = inApp {
    tap("editor-back")
    awaitTag("screen-designs")
    tap("rail-woods")
    tap("rail-designs")
    awaitTag("screen-designs")
    onNodeWithTag("screen-editor").assertDoesNotExist()
  }

  @Test
  fun choosingDesignsInADesignForgetsIt() = inApp {
    tap("rail-designs")
    awaitTag("screen-designs")
    tap("rail-woods")
    tap("rail-designs")
    awaitTag("screen-designs")
    onNodeWithTag("screen-editor").assertDoesNotExist()
  }

  @Test
  fun anotherDesignReplacesTheOpenOneAndKeepsItsOwnTab() = inApp {
    tap("tab-issues")
    tap("editor-back")
    open("oak")
    onNodeWithTag("tab-build").assertIsSelected()
    tap("rail-woods")
    tap("rail-designs")
    awaitEditorOf("Oak stripes")
  }

  @Test
  fun findingAWoodReturnsToTheOpenDesign() {
    val controller = AppController()
    inApp(controller = controller) {
      runOnIdle { controller.perform(AppAction.FIND_WOOD) }
      awaitTag("screen-woods")
      tap("rail-designs")
      awaitEditorOf("Example")
    }
  }

  @Test
  fun theListShowsTheDesignAsItWasLeft() = inApp {
    onNodeWithTag("editor-name").performTextReplacement("Gift board")
    tap("rail-designs")
    awaitTag("design-card-a")
    awaitUntil { "Gift board" in allText() }
  }

  /** The search still filters the list, so its field has to say so. */
  @Test
  fun theLumberPageKeepsItsSearch() =
    inApp(FakePlatform(storeWith(PlanLumber.w))) {
      tap("rail-lumber")
      tap("rack-wood-black-walnut")
      onNodeWithTag("rack-search").performTextReplacement("WAL 9")
      tap("rail-woods")
      tap("rail-lumber")
      onNodeWithTag("rack-search").assertTextContains("WAL 9")
      onNodeWithTag("rack-search").performTextReplacement("")
      // The wood opened before the search is open still.
      awaitUntil { "WAL 14" in allText() }
      assertEquals(1, onAllNodesWithTag("rack-wood-black-walnut").fetchSemanticsNodes().size)
    }
}
