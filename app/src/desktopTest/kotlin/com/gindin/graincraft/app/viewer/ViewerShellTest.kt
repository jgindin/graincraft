package com.gindin.graincraft.app.viewer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.gindin.graincraft.app.Destination
import com.gindin.graincraft.app.tagName
import com.gindin.graincraft.app.testutil.typeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val IN_ORDER = listOf("designs", "lumber", "shop", "woods", "settings")

/** The destinations, back between them, and what the shell does around every screen. */
@OptIn(ExperimentalTestApi::class)
class ViewerShellTest {
  @Test
  fun theDestinationsAreAlongTheBottomOfAPhoneAndDownTheSideOfATablet() {
    viewer(PHONE) {
      val tops = Destination.entries.map { bounds("nav-${it.tagName}").top }
      assertEquals(1, tops.distinct().size, "$tops")
      val lefts = IN_ORDER.map { bounds("nav-$it").left }
      assertEquals(lefts.sorted(), lefts)
      assertTrue(tops[0] > PHONE_HEIGHT - 120, "$tops")
    }
    viewer(TABLET) {
      val items = Destination.entries.map { bounds("nav-${it.tagName}") }
      assertEquals(1, items.map { it.left }.distinct().size, "$items")
      assertTrue(items.all { it.right < 120 }, "$items")
      val tops = IN_ORDER.map { bounds("nav-$it").top }
      assertEquals(tops.sorted(), tops)
    }
  }

  @Test
  fun everyDestinationShowsItsScreen() =
    viewer(PHONE) {
      for (destination in Destination.entries.reversed()) {
        tap("nav-${destination.tagName}").assertIsSelected()
        onNodeWithTag("screen-${destination.tagName}").assertIsDisplayed()
      }
    }

  @Test
  fun backFromADestinationGoesToDesigns() =
    viewer(PHONE) { device ->
      tap("nav-woods")
      tap("nav-shop")
      device.pressBack()
      waitForIdle()
      onNodeWithTag("nav-designs").assertIsSelected()
      onNodeWithTag("screen-designs").assertIsDisplayed()
    }

  @Test
  fun leavingTheAppSavesTheFieldBeingEdited() {
    val platform = platformWithBoards()
    viewer(PHONE, platform) { device ->
      tap("nav-shop")
      onNodeWithTag("shop-kerf").typeText("3/16")
      waitForIdle()
      assertTrue(platform.store.savedShopProfiles.isEmpty())
      device.leaveApp()
      waitForIdle()
      assertEquals(1, platform.store.savedShopProfiles.size)
    }
  }

  @Test
  fun aNoticeFromTheStoreShows() {
    val platform = platformWithBoards()
    platform.store.notices.add("A file was kept aside.")
    viewer(PHONE, platform) { onNodeWithText("A file was kept aside.").assertIsDisplayed() }
  }
}
