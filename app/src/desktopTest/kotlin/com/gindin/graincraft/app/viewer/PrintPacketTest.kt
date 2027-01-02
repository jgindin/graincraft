package com.gindin.graincraft.app.viewer

import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.RackStore
import com.gindin.graincraft.app.platform.PacketPrinter
import com.gindin.graincraft.app.platform.PrintResult
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.editor.inchFormatter
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.packet.ShopPacketExporter
import com.gindin.graincraft.core.shop.ShopProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

/** Records what it is given; its print screen stays up until the test closes it. */
internal class FakePrinter : PacketPrinter {
  val jobs = mutableListOf<Pair<String, String>>()
  var screen = CompletableDeferred<PrintResult>()

  override suspend fun print(jobName: String, html: String): PrintResult {
    jobs += jobName to html
    return screen.await()
  }
}

@OptIn(ExperimentalTestApi::class)
class PrintPacketTest {
  private val printer = FakePrinter()

  private fun printing(
    design: BoardDesign,
    store: RackStore = storeWith(emptyList()),
    check: ComposeUiTest.() -> Unit,
  ) = runDesktopComposeUiTest {
    val viewModel =
      BoardViewModel(
        load = { design },
        outsideChanges = MutableStateFlow(0),
        woods = MutableStateFlow(PreviewExamples.woods),
        profile = MutableStateFlow(ShopProfile()),
        formatter = MutableStateFlow(inchFormatter),
        compileDispatcher = Dispatchers.Unconfined,
      )
    val rack = sharedRack(store)
    setContent {
      val snackbars = remember { SnackbarHostState() }
      Scaffold(snackbarHost = { SnackbarHost(snackbars) }) {
        Button(
          rememberPacketPrint(viewModel, rack, printer, snackbars).start,
          Modifier.testTag("print"),
        ) {
          Text("Print")
        }
      }
    }
    waitForIdle()
    check()
  }

  private fun ComposeUiTest.press() {
    onNodeWithTag("print").performClick()
    waitForIdle()
  }

  @Test
  fun printSendsTheShopPacketUnderTheDesignsName() =
    printing(PreviewExamples.a) {
      press()
      val packet =
        ShopPacketExporter.html(
          PreviewExamples.compile(PreviewExamples.a),
          PreviewExamples.woods,
          ShopProfile(),
          inchFormatter,
        )
      assertEquals(listOf("Example" to packet), printer.jobs)
    }

  @Test
  fun secondPressWhilePrintingDoesNothing() =
    printing(PreviewExamples.a) {
      press()
      press()
      assertEquals(1, printer.jobs.size)
      printer.screen.complete(PrintResult.Closed)
      waitForIdle()
      press()
      assertEquals(2, printer.jobs.size)
    }

  @Test
  fun aFailureSaysWhy() =
    printing(PreviewExamples.a) {
      printer.screen.complete(PrintResult.Failed("no print service"))
      press()
      onNodeWithText("Couldn't print: no print service").assertIsDisplayed()
    }

  @Test
  fun aBoardThatCannotBeBuiltIsNotPrinted() =
    printing(PreviewExamples.a.copy(finished = Dimensions(inch(0), inch(12), inch(1)))) {
      press()
      assertEquals(emptyList(), printer.jobs)
    }

  @Test
  fun aRackStillLoadingIsWaitedForAndItsPiecesPrinted() {
    val reading = CompletableDeferred<Unit>()
    val inner = storeWith(PlanLumber.w)
    val store =
      object : RackStore by inner {
        override suspend fun loadRack(): RackLoad {
          reading.await()
          return inner.loadRack()
        }
      }
    printing(PreviewExamples.a, store) {
      press()
      assertEquals(emptyList(), printer.jobs)

      reading.complete(Unit)
      awaitUntil { printer.jobs.isNotEmpty() }

      val page = printer.jobs.single().second
      assertTrue("<h3>WAL 14 · 8/4 × 6-1/4&quot; × 50&quot; rough · top rack</h3>" in page)
      assertTrue("<td>Cut strip A from WAL 9, " in page)
    }
  }
}
