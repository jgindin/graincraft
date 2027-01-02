package com.gindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.platform.SaveResult
import com.gindin.graincraft.app.testutil.FakeFileDialogs
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.enterText
import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.core.packet.ShopPacketExporter
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.Removal
import com.gindin.graincraft.core.stock.RemovalReason
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val WIDE = 1400
private const val TALL = 900

@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class ExportPacketTest {
  private val compiled = PreviewExamples.compile(PreviewExamples.a.copy(name = "Walnut checker"))

  private suspend fun export(
    rack: RackLoad?,
    dialogs: FakeFileDialogs,
    compute: CoroutineDispatcher = Dispatchers.Unconfined,
    made: () -> Unit = {},
  ): SaveResult =
    exportPacket(
      compiled,
      rack,
      PreviewExamples.woods,
      ShopProfile(),
      inchFormatter,
      dialogs,
      compute,
      LumberPlanner(),
      made,
    )

  private val withoutLumber =
    ShopPacketExporter.html(compiled, PreviewExamples.woods, ShopProfile(), inchFormatter)

  @Test
  fun theOwnersPiecesAreInThePacketAndNotHeld() = runTest {
    val dialogs = FakeFileDialogs()
    export(RackLoad.Ready(Rack(PlanLumber.w)), dialogs)

    val page = dialogs.saves.single().contents
    assertTrue("<h3>WAL 14 · 8/4 × 6-1/4&quot; × 50&quot; rough · top rack</h3>" in page)
    assertTrue("These pieces are not held for this board." in page)
    assertTrue("<td>Cut strip A from WAL 9, " in page)
  }

  @Test
  fun aRackThatGivesNothingExportsThePacketWithoutLumber() = runTest {
    val removed = PlanLumber.wal14.copy(removed = Removal(1, RemovalReason.USED))
    val nothing =
      listOf(
        null,
        RackLoad.Newer,
        RackLoad.Unreadable("rack.json"),
        RackLoad.Ready(Rack()),
        RackLoad.Ready(Rack(listOf(removed))),
      )
    for (rack in nothing) {
      val dialogs = FakeFileDialogs()
      export(rack, dialogs)
      assertEquals(withoutLumber, dialogs.saves.single().contents, "$rack")
    }
  }

  @Test
  fun aPieceTooShortIsOnlySaidNotToBePlanned() = runTest {
    val dialogs = FakeFileDialogs()
    export(RackLoad.Ready(Rack(listOf(PlanLumber.wal20))), dialogs)
    val note = "<p>Not planned from your lumber: 4 Black Walnut strips.</p>\n"
    val page = dialogs.saves.single().contents
    assertTrue(note in page)
    assertEquals(withoutLumber, page.replace(note, ""))
  }

  @Test
  fun thePacketIsMadeOnItsDispatcher() = runTest {
    val waiting = mutableListOf<Runnable>()
    val compute =
      object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
          waiting += block
        }
      }
    val dialogs = FakeFileDialogs()
    val job = launch { export(RackLoad.Ready(Rack(PlanLumber.w)), dialogs, compute) }
    runCurrent()
    assertTrue(dialogs.saves.isEmpty())

    waiting.single().run()
    job.join()

    assertEquals(1, dialogs.saves.size)
  }

  /** The button shows a wait until then, and the user may look at the dialog for long. */
  @Test
  fun thePacketIsMadeBeforeTheDialogOpens() = runTest {
    val dialogs = FakeFileDialogs()
    var savesWhenMade = -1
    export(RackLoad.Ready(Rack()), dialogs, made = { savesWhenMade = dialogs.saves.size })
    assertEquals(0, savesWhenMade)
    assertEquals(1, dialogs.saves.size)
  }

  @Test
  fun exportUsesDefaultName() = runTest {
    val dialogs = FakeFileDialogs()
    val saved = export(RackLoad.Ready(Rack()), dialogs)

    val save = dialogs.saves.single()
    // The dialog adds the extension itself, so the name and extension together are the file name.
    assertEquals("Walnut checker - shop packet.html", "${save.suggestedName}.${save.extension}")
    assertEquals(withoutLumber, save.contents)
    assertEquals(dialogs.saveResult, saved)
  }

  @Test
  fun cancelledExportDoesNothing() {
    runTest {
      val dialogs = FakeFileDialogs().apply { saveResult = SaveResult.Cancelled }
      assertEquals(
        SaveResult.Cancelled,
        export(RackLoad.Ready(Rack()), dialogs),
      )
    }
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform()
      platform.dialogs.saveResult = SaveResult.Cancelled
      openInApp(platform)

      onNodeWithTag("editor-export").performClick()
      awaitUntil { platform.dialogs.saves.isNotEmpty() }
      waitForIdle()
      onNodeWithTag("snackbar-open-packet").assertDoesNotExist()
      assertTrue(platform.browser.openedFiles.isEmpty())
    }
  }

  @Test
  fun openInBrowserOpensSavedFile() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform()
      platform.dialogs.saveResult =
        SaveResult.Saved("/home/maker/Documents/Example - shop packet.html")
      openInApp(platform)

      onNodeWithTag("editor-export").performClick()
      awaitTag("snackbar-open-packet")
      onNodeWithText("Packet saved").assertExists()
      assertTrue(platform.dialogs.saves.single().contents.startsWith("<!DOCTYPE html>"))
      assertTrue(platform.browser.openedFiles.isEmpty())

      onNodeWithTag("snackbar-open-packet").performClick()
      awaitUntil { platform.browser.openedFiles.isNotEmpty() }
      assertEquals(
        listOf("/home/maker/Documents/Example - shop packet.html"),
        platform.browser.openedFiles,
      )
    }

  @Test
  fun aFailedSaveSaysWhyAndTheEditorKeepsSaving() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val platform = FakePlatform()
      platform.dialogs.saveResult = SaveResult.Failed("No space left on device")
      openInApp(platform)
      // An edit still waiting for autosave when the export fails.
      onNodeWithTag("dim-width").performTextReplacement("14")

      onNodeWithTag("editor-export").performClick()
      awaitUntil { allText().contains("Couldn't save: No space left on device") }
      onNodeWithTag("snackbar-open-packet").assertDoesNotExist()
      assertTrue(platform.browser.openedFiles.isEmpty())

      awaitUntil { platform.store.designs.getValue("a").finished.width == inch(14) }
      onNodeWithTag("dim-length").enterText("20")
      awaitUntil { platform.store.designs.getValue("a").finished.length == inch(20) }
    }

  @Test
  fun exportIsDisabledWhileTheDesignCannotBeBuilt() =
    runDesktopComposeUiTest(WIDE, TALL) {
      openInApp(FakePlatform())
      // A 40" board is over the 36" limit.
      onNodeWithTag("dim-length").enterText("40")
      awaitTag("compile-error")
      onNodeWithTag("editor-export").assertIsNotEnabled()
    }
}
