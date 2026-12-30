package com.gindin.graincraft

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.net.Uri
import android.print.PrintManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers.anyIntent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.gindin.graincraft.app.platform.AndroidPacketPrinter
import com.gindin.graincraft.app.platform.PrintResult
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.DesignDecode
import com.gindin.graincraft.core.design.DesignJson
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.EdgeTreatments
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.units.Length
import java.io.File
import kotlin.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val WAIT = 20_000L
private const val CLOSINGS = 10

/** What only a device can show: its file picker's answer, its files, turning it, and printing. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppOnAndroidTest {
  @get:Rule val app = createAndroidComposeRule<MainActivity>()

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val context = instrumentation.targetContext
  private val device = UiDevice.getInstance(instrumentation)

  @Before fun listenForThePicker() = Intents.init()

  @After
  fun leaveTheDeviceAsItWas() {
    Intents.release()
    device.setOrientationNatural()
    device.unfreezeRotation()
  }

  /** Imports a board called [name], with this test answering for the system's file picker. */
  private fun importBoard(name: String) {
    val file = File(context.cacheDir, "$name.graincraft.json")
    file.writeText(DesignJson.encode(checkerboard.copy(id = name, name = name)))
    val answer = ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
    Intents.intending(anyIntent()).respondWith(answer)
    app.onNodeWithText("Import").performClick()
    app.waitUntilAtLeastOneExists(hasText(name), WAIT)
  }

  private fun openBoard(name: String) {
    importBoard(name)
    app.onNodeWithText(name).performClick()
    app.waitUntilAtLeastOneExists(hasTestTag("board-name"), WAIT)
  }

  @Test
  fun theAppStartsOnDesigns() {
    app.onNodeWithTag("screen-designs").assertIsDisplayed()
  }

  @Test
  fun anImportedBoardIsKeptInAFile() {
    importBoard("Kept")
    val saved = File(context.filesDir, "workspace/designs").listFiles().orEmpty()
    assertTrue(
      saved.joinToString(),
      saved.any { (DesignJson.decode(it.readText()) as? DesignDecode.Ok)?.design?.name == "Kept" },
    )
    app.activityRule.scenario.recreate()
    app.waitUntilAtLeastOneExists(hasText("Kept"), WAIT)
  }

  @Test
  fun turningTheDeviceKeepsTheBoardOpenAndSoDoesANewActivity() {
    openBoard("Turned")
    device.setOrientationLeft()
    app.waitForIdle()
    app.onNodeWithTag("board-name").assertTextEquals("Turned")
    app.activityRule.scenario.recreate()
    app.waitUntilAtLeastOneExists(hasTestTag("board-name"), WAIT)
    app.onNodeWithTag("board-name").assertTextEquals("Turned")
  }

  @Test
  fun printHandsADocumentToAndroid() {
    openBoard("Printed")
    // From here the app's own requests must reach Android.
    Intents.release()
    Intents.init()
    // Print is off until the board is worked out.
    app.waitUntilAtLeastOneExists(hasTestTag("board-print") and isEnabled(), WAIT)
    app.onNodeWithTag("board-print").performClick()
    assertTrue(device.wait(Until.hasObject(By.pkg("com.android.printspooler")), WAIT))
    val jobs = app.activity.getSystemService(PrintManager::class.java).printJobs
    assertEquals(listOf("Printed"), jobs.map { it.info.label })
    device.pressBack()
  }

  /** Someone who goes back while Android still writes the pages must not take the app down. */
  @Test
  fun closingThePrintScreenEarlyKeepsTheAppRunning() {
    openBoard("Closed early")
    Intents.release()
    Intents.init()
    val printScreen = By.pkg("com.android.printspooler")
    repeat(CLOSINGS) { time ->
      app.waitUntilAtLeastOneExists(hasTestTag("board-print") and isEnabled(), WAIT)
      app.onNodeWithTag("board-print").performClick()
      assertTrue("opening $time", device.wait(Until.hasObject(printScreen), WAIT))
      // The pages are written at some moment after the screen appears, so each time waits longer.
      Thread.sleep(time % 10 * 100L)
      device.pressBack()
      assertTrue("closing $time", device.wait(Until.gone(printScreen), WAIT))
    }
    app.onNodeWithTag("board-name").assertTextEquals("Closed early")
  }

  /** WebView never answers when the process that lays the pages out dies while it starts. */
  @Test
  fun printingGivesUpOnPagesThatAreNeverLaidOut() {
    val printer = AndroidPacketPrinter(app.activity, layoutLimit = Duration.ZERO)
    val result = runBlocking {
      printer.print("Never", "<html><head></head><body>Never</body></html>")
    }
    assertEquals(PrintResult.Failed("the pages could not be laid out"), result)
  }

  private companion object {
    val checkerboard =
      BoardDesign(
        id = "board",
        name = "Board",
        revision = 1,
        updatedAtMillis = 0,
        grainMode = GrainMode.END_GRAIN,
        finished = Dimensions(Length.inches(18), Length.inches(12), Length.inches(1, 1, 2)),
        pattern = PatternSpec.Checkerboard("black-walnut", "hard-maple", Length.inches(1, 1, 2)),
        edges = EdgeTreatments(),
      )
  }
}
