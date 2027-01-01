package com.gindin.graincraft.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.editor.allText
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.editor.textOf
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.viewer.tap
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred

/** Leaving a design whose last change can't be written, or not yet. */
@OptIn(ExperimentalTestApi::class)
class LeavingUnsavedTest {
  private val controller = AppController()

  /** Design "a", come to from Woods, with a width of 14" that the full disk doesn't take. */
  private fun withAFullDisk(check: DesktopComposeUiTest.(FakePlatform) -> Unit) =
    inApp(controller = controller) { platform ->
      tap("rail-woods")
      tap("rail-designs")
      awaitTag("dim-width")
      onNodeWithTag("dim-width").performTextReplacement("14")
      platform.store.writeFailure = IOException("No space left on device")
      check(platform)
    }

  private fun ComposeUiTest.assertStillOpenWithTheEdit() {
    waitForIdle()
    onNodeWithTag("screen-editor").assertExists()
    awaitUntil { "Couldn't save; will retry" in allText() }
    onNodeWithTag("dim-width").assertTextContains("14", substring = true)
    onNodeWithTag("editor-undo").assertIsEnabled()
  }

  @Test
  fun theRailStaysUntilTheWriteWorks() = withAFullDisk { platform ->
    tap("rail-woods")
    assertStillOpenWithTheEdit()
    tap("editor-undo")
    awaitUntil { textOf("dim-width").trimEnd('"') == "12" }
    onNodeWithTag("dim-width").performTextReplacement("15")
    platform.store.writeFailure = null
    tap("rail-woods")
    awaitTag("screen-woods")
    assertEquals(inch(15), platform.store.designs.getValue("a").finished.width)
  }

  @Test
  fun theMousesBackStaysUntilTheWriteWorks() = withAFullDisk { platform ->
    mouse(BACK)
    assertStillOpenWithTheEdit()
    platform.store.writeFailure = null
    mouse(BACK)
    awaitTag("screen-woods")
    assertEquals(inch(14), platform.store.designs.getValue("a").finished.width)
  }

  @Test
  fun everyOtherWayOutStaysToo() = withAFullDisk { platform ->
    val ways =
      listOf(
        { tap("editor-back") },
        { tap("rail-designs") },
        { controller.perform(AppAction.BACK) },
        { controller.perform(AppAction.NEW_DESIGN) },
        { controller.perform(AppAction.FIND_WOOD) },
      )
    for (leave in ways) {
      leave()
      assertStillOpenWithTheEdit()
    }
    // What those would have gone on to do has not been kept for later.
    platform.store.writeFailure = null
    tap("editor-back")
    awaitTag("screen-designs")
    waitForIdle()
    onNodeWithTag("new-name").assertDoesNotExist()
    tap("rail-woods")
    awaitTag("woods-search")
    waitForIdle()
    onNodeWithTag("woods-search").assertIsNotFocused()
  }

  @Test
  fun aFileThatIsNeverOverwrittenTrapsNobody() = withAFullDisk { platform ->
    platform.store.writeFailure = IllegalStateException("a.graincraft.json is newer")
    tap("rail-woods")
    awaitTag("screen-woods")
    awaitUntil { "Couldn't save “Example”: a.graincraft.json is newer." in allText() }
  }

  @Test
  fun anEditMadeDuringASlowWriteIsWrittenBeforeLeaving() = inApp { platform ->
    val disk = CompletableDeferred<Unit>()
    onNodeWithTag("editor-name").performTextReplacement("First")
    platform.store.designSaveGate = disk
    tap("rail-woods")
    onNodeWithTag("editor-name").performTextReplacement("Second")
    disk.complete(Unit)
    awaitTag("screen-woods")
    assertEquals("Second", platform.store.designs.getValue("a").name)
  }

  @Test
  fun aMenuOpenedWhileBackIsWritingKeepsTheDesignOpen() = inApp { platform ->
    val disk = CompletableDeferred<Unit>()
    onNodeWithTag("editor-name").performTextReplacement("First")
    platform.store.designSaveGate = disk
    mouse(BACK)
    tap("checker-a")
    awaitTag("checker-a-search")
    disk.complete(Unit)
    awaitUntil { platform.store.savedDesigns.isNotEmpty() }
    waitForIdle()
    onNodeWithTag("screen-editor").assertExists()
    onNodeWithTag("checker-a-search").assertExists()
  }

  @Test
  fun backWhileARailClickIsWritingIsIgnored() = inApp { platform ->
    val disk = CompletableDeferred<Unit>()
    onNodeWithTag("editor-name").performTextReplacement("First")
    platform.store.designSaveGate = disk
    tap("rail-woods")
    mouse(BACK)
    disk.complete(Unit)
    awaitTag("screen-woods")
    waitForIdle()
    onNodeWithTag("screen-woods").assertExists()
  }
}
