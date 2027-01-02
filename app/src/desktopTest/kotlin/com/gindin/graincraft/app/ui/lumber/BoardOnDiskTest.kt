package com.gindin.graincraft.app.ui.lumber

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.App
import com.gindin.graincraft.app.AppGraph
import com.gindin.graincraft.app.data.FileWorkspaceStore
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.platform.SkiaArgbImageFactory
import com.gindin.graincraft.app.testutil.FakeExternalBrowser
import com.gindin.graincraft.app.testutil.FakeFileDialogs
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.openWood
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.library.awaitLumber
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.core.stock.Rack
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.runBlocking

private const val NOW = 1_700_000_000_000L

/** The whole app over files on disk, from the start of a board until after it is built. */
@OptIn(ExperimentalPathApi::class, ExperimentalTestApi::class)
class BoardOnDiskTest {
  private fun app(root: Path, check: ComposeUiTest.() -> Unit) =
    runDesktopComposeUiTest(1280, 1000) {
      val graph =
        AppGraph(
          FileWorkspaceStore(root) { NOW },
          FakeFileDialogs(),
          FakeExternalBrowser(),
          clock = { NOW },
          newId = { UUID.randomUUID().toString() },
          storage = FakePlatform().storage,
          images = SkiaArgbImageFactory,
        )
      setContent { App(graph) }
      awaitLumber("a")
      check()
    }

  private fun rackIn(root: Path): Rack = runBlocking {
    assertIs<RackLoad.Ready>(FileWorkspaceStore(root) { NOW }.loadRack()).rack
  }

  @Test
  fun aBoardBuiltFromTheRackIsStillSoAfterARestart() {
    val root = createTempDirectory("board-built")
    try {
      runBlocking {
        val store = FileWorkspaceStore(root) { NOW }
        store.saveDesign(PreviewExamples.a.copy(id = "a"), null)
        store.saveRack(Rack(PlanLumber.w), null)
      }
      app(root) {
        onNodeWithTag("design-card-a").performClick()
        awaitTag("tab-lumber")
        tap("tab-lumber")
        awaitTag("plan-piece-wal14")
        tap("board-start")
        awaitTag("start-piece-wal14")
        awaitUntil {
          onAllNodes(hasTestTag("start-confirm") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        tap("start-confirm")
        for (id in listOf("wal14", "wal9")) {
          awaitTag("plan-record-$id")
          tap("plan-record-$id")
          tap("cut-save")
          awaitTag("plan-piece-$id-cut-1")
        }
        tap("board-menu")
        tap("board-mark-built")
        tap("built-confirm")
        awaitTag("board-start")
        awaitUntil { rackIn(root).builds.single().builtAtMillis != null }
      }
      app(root) {
        onNodeWithTag("design-lumber-a", useUnmergedTree = true)
          .assertTextEquals("Built 2023-11-14")
        assertEquals(2, rackIn(root).builds.single().cuts.size)
        tap("rail-lumber")
        openWood("black-walnut")
        onNodeWithTag("rack-row-WAL_14").assertTextContains("26-7/8\"", substring = true)
        onNodeWithTag("rack-row-WAL_14.1").assertTextContains("1-1/8\"", substring = true)
        onNodeWithTag("rack-row-WAL_9").assertDoesNotExist()
      }
    } finally {
      root.deleteRecursively()
    }
  }
}
