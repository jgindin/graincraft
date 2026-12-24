package com.jaygindin.graincraft.app.ui.shop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import com.jaygindin.graincraft.app.App
import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.app.testutil.press
import com.jaygindin.graincraft.app.testutil.typeText
import com.jaygindin.graincraft.core.shop.ShopProfile
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Shop screen's percentage and degrees fields, typed as a person types them. */
@OptIn(ExperimentalTestApi::class)
class ShopNumberFieldsTest {
  private fun ComposeUiTest.openShop(platform: FakePlatform) {
    setContent { App(platform.graph) }
    onNodeWithTag("rail-shop").performClick()
    waitForIdle()
  }

  @Test
  fun millingWasteIsAPercentageSavedOnceWhenTheFieldIsLeft() = runComposeUiTest {
    val platform = FakePlatform()
    openShop(platform)

    // "2" is a percentage too, but not the one being typed.
    onNodeWithTag("shop-millingWaste").performScrollTo().typeText("25")
    waitForIdle()
    assertEquals(emptyList(), platform.store.savedShopProfiles)
    onNodeWithTag("shop-kerf").requestFocus()
    waitUntil { platform.store.savedShopProfiles.isNotEmpty() }
    assertEquals(listOf(0.25), platform.store.savedShopProfiles.map { it.millingWaste })
  }

  @Test
  fun aPercentageOutOfRangeSaysSoAndIsNotSaved() = runComposeUiTest {
    val platform = FakePlatform()
    openShop(platform)

    onNodeWithTag("shop-millingWaste").performScrollTo().typeText("120")
    waitForIdle()
    onNodeWithText("Enter 0 to 100").assertExists()

    onNodeWithTag("shop-kerf").requestFocus()
    waitForIdle()
    onNodeWithText("Enter 0 to 100").assertDoesNotExist()
    assertEquals(emptyList(), platform.store.savedShopProfiles)
  }

  @Test
  fun escapeGoesBackToTheSavedPercentage() = runComposeUiTest {
    val platform = FakePlatform()
    openShop(platform)

    onNodeWithTag("shop-millingWaste").performScrollTo().typeText("25")
    onNodeWithTag("shop-millingWaste").press(Key.Escape)
    onNodeWithTag("shop-kerf").requestFocus()
    waitForIdle()
    assertEquals(emptyList(), platform.store.savedShopProfiles)
  }

  @Test
  fun retypingTheSamePercentageSavesNothing() = runComposeUiTest {
    val platform = FakePlatform()
    platform.store.shopProfile = ShopProfile(millingWaste = 0.07)
    openShop(platform)

    onNodeWithTag("shop-millingWaste").performScrollTo().typeText("7")
    onNodeWithTag("shop-millingWaste").press(Key.Enter)
    waitForIdle()
    assertEquals(emptyList(), platform.store.savedShopProfiles)
  }

  @Test
  fun retypingTheSameBladeTiltSavesNothing() = runComposeUiTest {
    val platform = FakePlatform()
    openShop(platform)

    onNodeWithTag("shop-max-tilt").performScrollTo().typeText("45")
    onNodeWithTag("shop-max-tilt").press(Key.Enter)
    waitForIdle()
    assertEquals(emptyList(), platform.store.savedShopProfiles)
  }
}
