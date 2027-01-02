package com.gindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.viewer.oak
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WIDE = 1400
private const val TALL = 900
private const val WAIT_MILLIS = 10_000L

/** The editor inside the app: its layout beside the rail, and leaving it without losing edits. */
@OptIn(ExperimentalTestApi::class)
class EditorNavigationTest {
  @Test
  fun narrowWindowCollapsesToTabs() {
    // In the app, beside the rail: the threshold is the window's width, not the editor's.
    // 1250 leaves the editor only 1170 dp beside the rail, yet the window is wide enough.
    runDesktopComposeUiTest(1250, 800) {
      openInApp(FakePlatform())
      onNodeWithTag("tab-preview").assertDoesNotExist()
      onNodeWithTag("preview-canvas").assertExists()
      onNodeWithTag("tab-build").assertIsSelected()
      awaitTag("stage-1")
    }
    runDesktopComposeUiTest(1100, 800) {
      openInApp(FakePlatform())
      onNodeWithTag("tab-preview").assertIsSelected()
      onNodeWithTag("preview-canvas").assertExists()
      onNodeWithTag("tab-lumber").performClick()
      awaitTag("lumber-total")
      onNodeWithTag("preview-canvas").assertDoesNotExist()
    }
  }

  @Test
  fun theLumberTabPlansFromTheAppsRack() =
    runDesktopComposeUiTest(WIDE, TALL) {
      openInApp(FakePlatform(storeWith(PlanLumber.w)))
      onNodeWithTag("tab-lumber").performClick()
      awaitTag("plan-piece-wal14")
    }

  @Test
  fun aSecondBoardShowsItsOwnPlan() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform(storeWith(PlanLumber.w + PlanLumber.oak1))
      platform.store.designs["oak"] = oak.copy(id = "oak")
      openInApp(platform)
      onNodeWithTag("tab-lumber").performClick()
      awaitTag("plan-piece-wal14")

      onNodeWithTag("editor-back").performClick()
      awaitTag("design-card-oak")
      onNodeWithTag("design-card-oak").performClick()
      awaitTag("tab-lumber")
      onNodeWithTag("tab-lumber").performClick()
      awaitTag("plan-piece-oak1")
      onNodeWithTag("plan-piece-wal14").assertDoesNotExist()
    }

  @Test
  fun resultsTabsAreBuildLumberIssuesLeftToRight() =
    runDesktopComposeUiTest(WIDE, TALL) {
      openInApp(FakePlatform())
      assertEquals(listOf("tab-build", "tab-lumber", "tab-issues"), tabTagsLeftToRight())
    }

  @Test
  fun narrowTabsArePreviewBuildLumberIssues() =
    runDesktopComposeUiTest(1100, 800) {
      openInApp(FakePlatform())
      assertEquals(
        listOf("tab-preview", "tab-build", "tab-lumber", "tab-issues"),
        tabTagsLeftToRight(),
      )
    }

  @Test
  fun openingADesignShowsTheEditorAndBackSavesFirst() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform()
      openInApp(platform)

      onNodeWithTag("dim-width").performTextReplacement("14")
      // Back must write the change at once rather than lose it to the autosave delay.
      onNodeWithTag("editor-back").performClick()
      awaitTag("screen-designs")
      assertEquals(inch(14), platform.store.designs.getValue("a").finished.width)
      onNodeWithTag("screen-editor").assertDoesNotExist()
    }

  @Test
  fun aNameTypedJustBeforeBackIsSaved() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform()
      openInApp(platform)

      onNodeWithTag("editor-name").performTextReplacement("Walnut checker")
      onNodeWithTag("editor-back").performClick()
      awaitTag("screen-designs")
      assertEquals("Walnut checker", platform.store.designs.getValue("a").name)
    }

  @Test
  fun aChangeFromAnotherDeviceShowsInTheOpenEditor() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform()
      openInApp(platform)
      platform.store.changeOutside {
        val open = designs.getValue("a")
        designs["a"] = open.copy(name = "Theirs", finished = open.finished.copy(width = inch(11)))
      }
      waitUntil(timeoutMillis = WAIT_MILLIS) {
        onAllNodesWithText(changedElsewhere("Theirs")).fetchSemanticsNodes().isNotEmpty()
      }
      onNodeWithTag("editor-name").assertTextContains("Theirs")
      onNodeWithTag("dim-width").assertTextContains("11", substring = true)
    }

  @Test
  fun aDesignDeletedOnAnotherDeviceClosesItsEditor() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform()
      openInApp(platform)
      platform.store.changeOutside { designs.remove("a") }
      awaitTag("screen-designs")
      onNodeWithTag("screen-editor").assertDoesNotExist()
      assertEquals(emptyList(), platform.store.savedDesigns)
    }

  @Test
  fun leavingThroughTheRailSavesTypedEdits() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform()
      openInApp(platform)

      onNodeWithTag("editor-name").performTextReplacement("Gift board")
      onNodeWithTag("dim-length").performTextReplacement("20")
      // The length field still has focus: leaving it for the rail commits its text.
      onNodeWithTag("rail-woods").performClick()
      awaitTag("screen-woods")
      val saved = platform.store.designs.getValue("a")
      assertEquals("Gift board", saved.name)
      assertEquals(inch(20), saved.finished.length)
    }
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.tabTagsLeftToRight(): List<String> =
  listOf("tab-preview", "tab-build", "tab-lumber", "tab-issues")
    .filter { onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() }
    .sortedBy { onNodeWithTag(it).fetchSemanticsNode().boundsInRoot.left }
