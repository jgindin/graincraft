package com.gindin.graincraft.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.gindin.graincraft.app.testutil.FakePlatform
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AppShellTest {
  @Test
  fun railSwitchesDestinations() = runComposeUiTest {
    setContent { App(FakePlatform().graph) }

    onNodeWithTag("rail-designs").assertIsSelected()
    onNodeWithTag("screen-designs").assertExists()

    for (name in listOf("lumber", "shop", "woods", "settings", "designs")) {
      onNodeWithTag("rail-$name").performClick()
      onNodeWithTag("rail-$name").assertIsSelected()
      onNodeWithTag("screen-$name").assertExists()
      for (other in listOf("designs", "lumber", "shop", "woods", "settings") - name) {
        onNodeWithTag("rail-$other").assertIsNotSelected()
        onNodeWithTag("screen-$other").assertDoesNotExist()
      }
    }
  }

  @Test
  fun railListsDesignsLumberShopWoodsAndSettings() = runComposeUiTest {
    setContent { App(FakePlatform().graph) }
    val names = listOf("Designs", "Lumber", "Shop", "Woods", "Settings")
    val tops = names.map { name ->
      onNodeWithTag("rail-${name.lowercase()}")
        .assertTextContains(name)
        .getUnclippedBoundsInRoot()
        .top
    }
    assertEquals(tops.sorted(), tops)
    assertEquals(tops.size, tops.distinct().size)
  }

  @Test
  fun aSettingsFileKeptAsideIsReportedOnce() = runComposeUiTest {
    val platform = FakePlatform()
    val notice = "Couldn't read your custom woods; it was kept as custom-woods.unreadable-1.json"
    platform.store.notices.add(notice)
    setContent { App(platform.graph) }

    waitUntil(timeoutMillis = 10_000) {
      onAllNodesWithText(notice).fetchSemanticsNodes().isNotEmpty()
    }
    onNodeWithTag("app-notice").assertExists()
    // Shown means handled: the store forgets it, so it is not shown again.
    waitUntil(timeoutMillis = 10_000) { platform.store.notices.pending.value.isEmpty() }
  }
}
