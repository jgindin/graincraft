package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.App
import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.customWood
import com.jaygindin.graincraft.app.testutil.enterText
import com.jaygindin.graincraft.app.testutil.inch
import com.jaygindin.graincraft.app.testutil.mockupRack
import com.jaygindin.graincraft.app.testutil.openWood
import com.jaygindin.graincraft.app.testutil.press
import com.jaygindin.graincraft.app.testutil.stockPiece
import com.jaygindin.graincraft.app.testutil.surfaced
import com.jaygindin.graincraft.core.stock.PieceThickness
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.wood.WoodSpecies
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PieceDialogTest {
  private val olive = customWood("custom-olive", "Olive")

  private fun open(
    rack: Rack,
    customs: List<WoodSpecies> = emptyList(),
    test: ComposeUiTest.(FakePlatform) -> Unit,
  ) =
    runDesktopComposeUiTest(1280, 1000) {
      val store = FakeWorkspaceStore(customWoods = customs, rack = RackLoad.Ready(rack))
      val platform = FakePlatform(store)
      setContent { App(platform.graph) }
      onNodeWithTag("rail-rack").performClick()
      waitForIdle()
      test(platform)
    }

  private fun threeWalnuts(): Rack {
    val size = surfaced(inch(1), inch(3), inch(20))
    return Rack(
      pieces = (1..3).map { stockPiece("w$it", "WAL $it", "black-walnut", size) },
    )
  }

  private fun ComposeUiTest.typeWalnut(width: String = "3", length: String = "20") {
    onNodeWithTag("rack-add").performClick()
    onNodeWithTag("piece-wood").performClick()
    onNodeWithTag("piece-wood-black-walnut").performClick()
    onNodeWithTag("piece-surfaced").performClick()
    // A new piece's sizes start blank, so typing needs no clearing first.
    onNodeWithTag("piece-thickness").run {
      performTextInput("13/16")
      press(Key.Enter)
    }
    onNodeWithTag("piece-width").run {
      performTextInput(width)
      press(Key.Enter)
    }
    onNodeWithTag("piece-length").run {
      performTextInput(length)
      press(Key.Enter)
    }
    waitForIdle()
  }

  @Test
  fun addFourGivesFourLabels() =
    open(threeWalnuts()) { platform ->
      typeWalnut()
      onNodeWithTag("piece-count").performTextReplacement("4")
      onNodeWithTag("piece-location").performTextReplacement("offcut bin 2")
      onNodeWithTag("piece-price").performTextReplacement("14.5")
      onNodeWithTag("piece-add").assertTextEquals("Adds WAL 4 to WAL 7").performClick()
      waitForIdle()
      val added = platform.store.savedRacks.last().pieces.drop(3)
      assertEquals(listOf("WAL 4", "WAL 5", "WAL 6", "WAL 7"), added.map { it.label.toString() })
      assertTrue(added.all { it.location == "offcut bin 2" && it.pricePerBoardFoot == 1450L })
      assertEquals(surfaced(inch(0, 13, 16), inch(3), inch(20)), added[0].size)
      onNodeWithTag("piece-add").assertDoesNotExist()
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_7").assertExists()
    }

  @Test
  fun woodMenuSearches() =
    open(threeWalnuts()) {
      onNodeWithTag("rack-add").performClick()
      onNodeWithTag("piece-wood").performClick()
      onNodeWithTag("piece-wood-american-cherry").assertExists()
      onNodeWithTag("piece-wood-search").performTextReplacement("WAL")
      waitForIdle()
      onNodeWithTag("piece-wood-american-cherry").assertDoesNotExist()
      onNodeWithTag("piece-wood-search").performTextReplacement("zebra?")
      onNodeWithText("No wood matches").assertExists()
      onNodeWithTag("piece-wood-search").performTextReplacement("black wal")
      onNodeWithTag("piece-wood-black-walnut").performClick()
      waitForIdle()
      onNodeWithTag("piece-wood").assertTextContains("Black Walnut")
      // The search starts empty the next time the menu opens.
      onNodeWithTag("piece-wood").performClick()
      onNodeWithTag("piece-wood-american-cherry").assertExists()
    }

  @Test
  fun locationSuggestsEarlierOnes() =
    open(mockupRack()) {
      onNodeWithTag("rack-add").performClick()
      onNodeWithTag("piece-location").performTextInput("BIN")
      waitForIdle()
      onNodeWithText("top shelf").assertDoesNotExist()
      onNodeWithText("offcut bin 2").performClick()
      waitForIdle()
      onNodeWithTag("piece-location").assertTextContains("offcut bin 2")
    }

  @Test
  fun addAnotherKeepsValues() =
    open(threeWalnuts()) { platform ->
      typeWalnut()
      onNodeWithTag("piece-add").assertTextEquals("Adds WAL 4")
      onNodeWithTag("piece-add-another").performClick()
      waitForIdle()
      assertEquals(4, platform.store.savedRacks.last().pieces.size)
      onNodeWithTag("piece-width").assertTextContains("3\"")
      onNodeWithTag("piece-add").assertTextEquals("Adds WAL 5")
    }

  @Test
  fun newCustomWoodAsksForCode() {
    val rack = Rack(codes = mapOf("custom-pear" to "PEAR"))
    open(rack, listOf(olive, customWood("custom-pear", "Pear"))) { platform ->
      onNodeWithTag("rack-add").performClick()
      // Empty fields are not errors yet.
      onNodeWithText("At least 1/16\"").assertDoesNotExist()
      onNodeWithTag("piece-add").assertIsNotEnabled()
      onNodeWithTag("piece-code").assertDoesNotExist()
      onNodeWithTag("piece-wood").performClick()
      onNodeWithTag("piece-wood-search").performTextReplacement("oli")
      onNodeWithTag("piece-wood-custom-olive").performClick()
      onNodeWithTag("piece-width").enterText("3")
      onNodeWithTag("piece-length").enterText("20")
      onNodeWithTag("piece-code").assertTextContains("OLIV")
      onNodeWithTag("piece-add").assertTextEquals("Adds OLIV 1").assertIsEnabled()
      onNodeWithTag("piece-code").performTextReplacement("OLV")
      onNodeWithText("Two or four letters").assertExists()
      onNodeWithTag("piece-add").assertIsNotEnabled()
      onNodeWithTag("piece-code").performTextReplacement("PEAR")
      onNodeWithText("Another wood in the rack has this code").assertExists()
      onNodeWithTag("piece-add").assertIsNotEnabled()
      onNodeWithTag("piece-code").performTextReplacement("ol")
      onNodeWithTag("piece-add").assertTextEquals("Adds OL 1").performClick()
      waitForIdle()
      val saved = platform.store.savedRacks.last()
      assertEquals("OL", saved.codes["custom-olive"])
      assertEquals("OL 1", saved.pieces.single().label.toString())
    }
  }

  @Test
  fun sizeErrorsBlockAdd() =
    open(threeWalnuts()) {
      typeWalnut(width = "25")
      onNodeWithText("At most 24\"").assertExists()
      onNodeWithTag("piece-add").assertIsNotEnabled()
      onNodeWithTag("piece-width").enterText("3")
      onNodeWithTag("piece-price").performTextReplacement("9.5.0")
      onNodeWithText("A price like 9.50").assertExists()
      onNodeWithTag("piece-add").assertIsNotEnabled()
      onNodeWithTag("piece-price").performTextReplacement("")
      onNodeWithTag("piece-count").performTextReplacement("51")
      onNodeWithText("1 to 50").assertExists()
      onNodeWithTag("piece-add").assertIsNotEnabled()
    }

  @Test
  fun warnsOnlyWhenNotWorthKeeping() =
    open(threeWalnuts()) {
      typeWalnut(width = "3", length = "10")
      onNodeWithText("Not worth keeping:").assertExists()
      onNodeWithTag("piece-length").enterText("20")
      waitForIdle()
      // What a piece worth keeping is good for is Check a piece's to say, not Add's.
      onNodeWithTag("piece-verdict").assertDoesNotExist()
      onNodeWithTag("piece-fields-scrollbar").assertExists()
    }

  @Test
  fun editingSizeRechecksAndKeepsLabel() =
    open(mockupRack()) { platform ->
      openWood("american-cherry")
      onNodeWithTag("rack-row-CHE_1").performClick()
      onNodeWithTag("piece-edit").performClick()
      onNodeWithTag("piece-wood").assertIsNotEnabled()
      onNodeWithTag("piece-count").assertDoesNotExist()
      onNodeWithTag("piece-surfaced").performClick()
      onNodeWithTag("piece-thickness").enterText("3/4")
      onNodeWithTag("piece-save").performClick()
      waitForIdle()
      val cherry = platform.store.savedRacks.last().pieces.single { it.id == "che-1" }
      assertEquals("CHE 1", cherry.label.toString())
      assertEquals(PieceThickness.Surfaced(inch(0, 3, 4)), cherry.size.thickness)
      assertEquals(950L, cherry.pricePerBoardFoot)
      onNodeWithText("""3/4" × 6-1/4" × 30" · top shelf""").assertExists()
    }
}
