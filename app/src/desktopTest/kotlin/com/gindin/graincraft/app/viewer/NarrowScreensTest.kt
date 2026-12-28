package com.gindin.graincraft.app.viewer

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.mockupRack
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.Rack
import kotlin.test.Test
import kotlin.test.assertTrue

/** What the screens shared with the desktop do differently at a phone's width. */
@OptIn(ExperimentalTestApi::class)
class NarrowScreensTest {
  private fun phone(rack: Rack = mockupRack(), check: ComposeUiTest.() -> Unit) {
    val store = FakeWorkspaceStore(rack = RackLoad.Ready(rack))
    viewer(PHONE, FakePlatform(store, registered = false), turns = false) { check() }
  }

  /** Every control of [tags] is in the window and tall enough that its text is not squeezed. */
  private fun ComposeUiTest.assertFits(vararg tags: String) {
    for (tag in tags) {
      onNodeWithTag(tag).assertIsDisplayed()
      val at = bounds(tag)
      assertTrue(at.left >= 0 && at.right <= PHONE_WIDTH, "$tag is at $at")
      assertTrue(at.height <= ONE_LINE, "$tag is ${at.height} high, so its text is squeezed")
    }
  }

  @Test
  fun woodsSearchFiltersAndRowsFit() = phone {
    tap("nav-woods")
    assertFits(
      "woods-search",
      "woods-filter-recommended_only",
      "woods-filter-hide_not_suitable",
      "woods-filter-custom",
      "wood-edge-hard-maple",
      "wood-end-hard-maple",
    )
    assertTrue(bounds("wood-row-hard-maple").height < THREE_LINES)
  }

  @Test
  fun tappingARatingOpensTheWood() = phone {
    tap("nav-woods")
    tap("wood-edge-hard-maple")
    onNodeWithTag("wood-reasons-hard-maple").assertExists()
  }

  @Test
  fun aCustomWoodsRatingsWrapRatherThanBreakAWord() = phone {
    tap("nav-woods")
    tap("woods-add-custom")
    assertTrue(bounds("custom-rating-end").top > bounds("custom-rating-edge").top)
  }

  @Test
  fun rackActionsSearchAndRowsFit() = phone {
    tap("nav-lumber")
    tap("rack-wood-black-walnut")
    assertFits("rack-review", "rack-check", "rack-add", "rack-search", "rack-show-removed")
    assertTrue(bounds("rack-row-WAL_4").height < THREE_LINES)
    val title =
      onNode(hasText("Lumber") and hasAnyAncestor(hasTestTag("screen-lumber")))
        .fetchSemanticsNode()
        .boundsInRoot
    assertTrue(title.width > WHOLE_TITLE, "The title is cut off at ${title.width}")
  }

  @Test
  fun theFloatingButtonAddsAPiece() = phone {
    tap("nav-lumber")
    tap("rack-add")
    onNodeWithText("Add to Lumber").assertIsDisplayed()
  }

  @Test
  fun theFloatingButtonCoversNeitherTheLastPieceNorTheTotals() =
    phone(longRack()) {
      tap("nav-lumber")
      tap("rack-wood-black-walnut")
      onNodeWithTag("rack-list").performScrollToNode(hasTestTag("rack-row-WAL_40"))
      waitForIdle()
      assertTrue(bounds("rack-row-WAL_40").bottom <= bounds("rack-add").top)
      assertTrue(bounds("rack-total-all").right <= bounds("rack-add").left)
    }

  @Test
  fun settingsFitAndSpeakOfADeviceWithNoFolderToOpen() = phone {
    tap("nav-settings")
    assertFits("settings-theme", "settings-units", "settings-precision", "storage-local")
    assertTrue(
      bounds("settings-theme").top >
        onNodeWithText("Theme").fetchSemanticsNode().boundsInRoot.bottom - 1,
    )
    onNodeWithTag("storage-local").assertTextEquals("This device only")
    onNodeWithTag("settings-open-folder").assertDoesNotExist()
  }

  /** Forty pieces with prices, so the list scrolls and the totals are as long as they get. */
  private fun longRack(): Rack {
    val piece = mockupRack().pieces.first { it.label.code == "WAL" }
    return Rack(
      (1..LAST).map {
        piece.copy(
          id = "p$it",
          label = PieceLabel("WAL", listOf(it)),
          pricePerBoardFoot = 100_000_000_000,
        )
      },
    )
  }

  private companion object {
    const val LAST = 40
    const val ONE_LINE = 64f
    const val THREE_LINES = 170f
    const val WHOLE_TITLE = 70f
  }
}
