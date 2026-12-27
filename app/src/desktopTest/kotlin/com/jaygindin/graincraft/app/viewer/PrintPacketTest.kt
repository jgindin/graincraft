package com.jaygindin.graincraft.app.viewer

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
import com.jaygindin.graincraft.app.platform.PacketPrinter
import com.jaygindin.graincraft.app.platform.PrintResult
import com.jaygindin.graincraft.app.ui.editor.inchFormatter
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.packet.ShopPacketExporter
import com.jaygindin.graincraft.core.shop.ShopProfile
import kotlin.test.Test
import kotlin.test.assertEquals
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

  private fun printing(design: BoardDesign, check: ComposeUiTest.() -> Unit) =
    runDesktopComposeUiTest {
      val viewModel =
        BoardViewModel(
          load = { design },
          outsideChanges = MutableStateFlow(0),
          woods = MutableStateFlow(PreviewExamples.woods),
          profile = MutableStateFlow(ShopProfile()),
          formatter = MutableStateFlow(inchFormatter),
          compileDispatcher = Dispatchers.Unconfined,
        )
      setContent {
        val snackbars = remember { SnackbarHostState() }
        Scaffold(snackbarHost = { SnackbarHost(snackbars) }) {
          Button(rememberPacketPrint(viewModel, printer, snackbars), Modifier.testTag("print")) {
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
}
