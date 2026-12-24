package com.jaygindin.graincraft.app.ui.shop

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.jaygindin.graincraft.app.App
import com.jaygindin.graincraft.app.AppController
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.FakeWorkspaceStore
import com.jaygindin.graincraft.app.testutil.enterText
import com.jaygindin.graincraft.app.testutil.typeText
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async

@OptIn(ExperimentalTestApi::class)
class ShopScreenTest {
  private fun ComposeUiTest.openShop(platform: FakePlatform) {
    setContent { App(platform.graph) }
    onNodeWithTag("rail-shop").performClick()
    waitForIdle()
  }

  @Test
  fun kerfChangeIsSaved() = runComposeUiTest {
    val platform = FakePlatform()
    openShop(platform)

    onNodeWithTag("shop-kerf").enterText("3/32")

    waitUntil { platform.store.savedShopProfiles.isNotEmpty() }
    assertEquals(Length.inches(0, 3, 32), platform.store.shopProfile.kerf)
  }

  @Test
  fun millingWasteIsAPercentage() = runComposeUiTest {
    val platform = FakePlatform()
    openShop(platform)

    onNodeWithTag("shop-millingWaste").performScrollTo().performTextReplacement("25")
    waitUntil { platform.store.savedShopProfiles.isNotEmpty() }
    assertEquals(0.25, platform.store.shopProfile.millingWaste)

    // Out of range is not saved.
    val saves = platform.store.savedShopProfiles.size
    onNodeWithTag("shop-millingWaste").performTextReplacement("120")
    waitForIdle()
    assertEquals(saves, platform.store.savedShopProfiles.size)
  }

  @Test
  fun editsNewFields() = runComposeUiTest {
    val platform = FakePlatform()
    openShop(platform)

    onNodeWithTag("shop-max-tilt").performScrollTo().performTextReplacement("30")
    waitUntil { platform.store.shopProfile.maxBladeTiltDegrees == 30.0 }
    onNodeWithTag("shop-max-cut-depth").performScrollTo().enterText("2 1/2")
    waitUntil { platform.store.shopProfile.maxCutDepth == Length.inches(2, 1, 2) }
    onNodeWithTag("shop-min-panel-length").performScrollTo().enterText("15")
    waitUntil { platform.store.shopProfile.minPanelLength == Length.inches(15) }

    // A tilt past 45 degrees is not saved.
    val saves = platform.store.savedShopProfiles.size
    onNodeWithTag("shop-max-tilt").performTextReplacement("46")
    waitForIdle()
    assertEquals(saves, platform.store.savedShopProfiles.size)
  }

  @Test
  fun machineSwitchesAddAndRemoveTheWidth() = runComposeUiTest {
    val platform = FakePlatform()
    openShop(platform)
    onNodeWithTag("shop-drumSanderMaxWidth").assertDoesNotExist()

    onNodeWithTag("shop-drumSanderMaxWidth-switch").performScrollTo().performClick()
    waitUntil { platform.store.savedShopProfiles.isNotEmpty() }
    onNodeWithTag("shop-drumSanderMaxWidth").assertExists()
    onNodeWithTag("shop-planerMaxWidth-switch").performScrollTo().performClick()

    waitUntil { platform.store.shopProfile.planerMaxWidth == null }
    onNodeWithTag("shop-planerMaxWidth").assertDoesNotExist()
    assertEquals(ShopProfile().crosscutMaxWidth, platform.store.shopProfile.crosscutMaxWidth)
  }

  @Test
  fun bandsawSectionEditsProfile() = runComposeUiTest {
    val platform = FakePlatform()
    openShop(platform)

    onNodeWithTag("shop-resaw-height").performScrollTo().enterText("8")
    waitUntil { platform.store.shopProfile.resawMaxHeight == Length.inches(8) }
    onNodeWithTag("shop-bandsaw-kerf").performScrollTo().enterText("3/32")
    waitUntil { platform.store.shopProfile.bandsawKerf == Length.inches(0, 3, 32) }
    onNodeWithTag("shop-resaw-cleanup").performScrollTo().enterText("1/16")
    waitUntil { platform.store.shopProfile.resawCleanup == Length.inches(0, 1, 16) }

    onNodeWithTag("shop-has-bandsaw").performScrollTo().performClick()
    waitUntil { platform.store.shopProfile.resawMaxHeight == null }
    onNodeWithTag("shop-resaw-height").assertIsNotEnabled()

    onNodeWithTag("shop-has-bandsaw").performClick()
    waitUntil { platform.store.shopProfile.resawMaxHeight == Length.inches(6) }
    onNodeWithTag("shop-resaw-height").assertIsEnabled()
  }

  @Test
  fun closingTheWindowSavesALengthStillBeingTyped() = runComposeUiTest {
    val platform = FakePlatform()
    val controller = AppController()
    setContent { App(platform.graph, controller) }
    onNodeWithTag("rail-shop").performClick()
    waitForIdle()
    onNodeWithTag("shop-kerf").typeText("3/32")

    val closing = runOnIdle {
      CoroutineScope(Dispatchers.Unconfined).async { controller.prepareToClose(null) }
    }
    waitUntil { closing.isCompleted }
    assertEquals(Length.inches(0, 3, 32), platform.store.shopProfile.kerf)
  }

  @Test
  fun eachChangeKeepsTheOnesTheScreenHasNotShownYet() = runComposeUiTest {
    // The profile on screen stays as it was, as it does until the next frame.
    val changes = mutableListOf<(ShopProfile) -> ShopProfile>()
    setContent { GrainCraftTheme(false) { ShopContent(ShopProfile(), { changes += it }, {}) } }

    // Clicking the switch leaves the field, so the length is committed first.
    onNodeWithTag("shop-crosscutMaxWidth").performScrollTo().typeText("20")
    onNodeWithTag("shop-planerMaxWidth-switch").performScrollTo().performClick()
    waitForIdle()

    val saved = changes.fold(ShopProfile()) { profile, change -> change(profile) }
    assertEquals(
      ShopProfile().copy(crosscutMaxWidth = Length.inches(20), planerMaxWidth = null),
      saved,
    )
  }

  @Test
  fun resetAsksFirst() = runComposeUiTest {
    val platform =
      FakePlatform(
        FakeWorkspaceStore(shopProfile = ShopProfile(glue = "Hide glue", planerMaxWidth = null)),
      )
    openShop(platform)

    onNodeWithTag("shop-reset").performClick()
    waitForIdle()
    assertEquals("Hide glue", platform.store.shopProfile.glue)

    onNodeWithTag("shop-reset-cancel").performClick()
    waitForIdle()
    assertEquals("Hide glue", platform.store.shopProfile.glue)

    onNodeWithTag("shop-reset").performClick()
    onNodeWithTag("shop-reset-confirm").performClick()
    waitUntil { platform.store.shopProfile == ShopProfile() }
  }
}
