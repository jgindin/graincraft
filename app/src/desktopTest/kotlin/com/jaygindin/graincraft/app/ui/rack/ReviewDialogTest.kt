package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.App
import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.inch
import com.jaygindin.graincraft.app.testutil.openWood
import com.jaygindin.graincraft.app.testutil.reviewRack
import com.jaygindin.graincraft.core.stock.RemovalReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ReviewDialogTest {
  @Test
  fun listsEveryVerdictButWorthKeeping() =
    runDesktopComposeUiTest(1280, 1000) {
      val platform = FakePlatform(FakeWorkspaceStore(rack = RackLoad.Ready(reviewRack())))
      setContent { App(platform.graph) }
      onNodeWithTag("rail-rack").performClick()
      onNodeWithTag("rack-review").assertTextEquals("Review (3)").performClick()
      waitForIdle()
      onNodeWithTag("review-row-WAL_1").assertDoesNotExist()
      onNodeWithTag("review-row-WAL_5").assertDoesNotExist()
      onNodeWithTag("review-row-WAL_2")
        .assertTextContains("Not worth keeping", substring = true)
        .assertTextContains("Too short: parts are milled at least 12\" long.", substring = true)
      onNodeWithTag("review-row-WAL_3").assertTextContains("No board can use it", substring = true)
      onNodeWithTag("review-row-PIN_1")
        .assertTextContains("No cutting board should use it", substring = true)

      onNodeWithTag("review-remove-WAL_2").performClick()
      waitForIdle()
      val removed = platform.store.savedRacks.last().pieces.single { it.id == "m" }.removed
      assertEquals(RemovalReason.DISCARDED, removed?.reason)
      onNodeWithTag("review-row-WAL_2").assertDoesNotExist()

      onNodeWithTag("review-keep-WAL_3").performClick()
      waitForIdle()
      assertTrue(platform.store.savedRacks.last().pieces.single { it.id == "p" }.keptAnyway)
      onNodeWithTag("review-keep-PIN_1").performClick()
      waitForIdle()
      onNodeWithTag("review-close").performClick()
      onNodeWithTag("rack-review").assertTextEquals("Review (0)").assertIsNotEnabled()

      // Keep anyway is undone from the piece's details.
      openWood("black-walnut")
      onNodeWithTag("rack-row-WAL_3").performClick()
      onNodeWithTag("piece-keep-anyway").performClick()
      waitForIdle()
      assertFalse(platform.store.savedRacks.last().pieces.single { it.id == "p" }.keptAnyway)
      onNodeWithTag("rack-review").assertTextEquals("Review (1)")
      assertEquals(
        inch(30),
        platform.store.savedRacks.last().pieces.single { it.id == "p" }.size.length,
      )
    }
}
