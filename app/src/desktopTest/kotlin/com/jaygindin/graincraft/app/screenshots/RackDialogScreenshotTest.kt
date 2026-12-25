package com.jaygindin.graincraft.app.screenshots

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.jaygindin.graincraft.app.testutil.enterText
import com.jaygindin.graincraft.app.testutil.openWood
import com.jaygindin.graincraft.app.testutil.reviewRack
import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class RackDialogScreenshotTest {
  private fun add(theme: ThemeChoice, name: String) =
    rackShot(theme, name, dialog = true) {
      onNodeWithTag("rack-add").performClick()
      onNodeWithTag("piece-wood").performClick()
      onNodeWithTag("piece-wood-black-walnut").performClick()
      onNodeWithTag("piece-surfaced").performClick()
      onNodeWithTag("piece-thickness").enterText("13/16")
      onNodeWithTag("piece-width").enterText("2 1/2")
      onNodeWithTag("piece-length").enterText("20")
      onNodeWithTag("piece-location").performTextReplacement("offcut bin 2")
    }

  private fun review(theme: ThemeChoice, name: String) =
    rackShot(theme, name, dialog = true, rack = reviewRack()) {
      onNodeWithTag("rack-review").performClick()
    }

  private fun cut(theme: ThemeChoice, name: String) =
    rackShot(theme, name, dialog = true) {
      openWood("american-cherry")
      onNodeWithTag("rack-row-CHE_1").performClick()
      onNodeWithTag("piece-cut").performClick()
      onNodeWithTag("cut-marked-length").enterText("18")
      onNodeWithTag("cut-add-leftover").performClick()
      onNodeWithTag("cut-leftover-0-length").enterText("10")
    }

  @Test fun addLight() = add(ThemeChoice.LIGHT, "rack_add_light")

  @Test fun addDark() = add(ThemeChoice.DARK, "rack_add_dark")

  @Test fun reviewLight() = review(ThemeChoice.LIGHT, "rack_review_light")

  @Test fun reviewDark() = review(ThemeChoice.DARK, "rack_review_dark")

  @Test fun cutLight() = cut(ThemeChoice.LIGHT, "rack_cut_light")

  @Test fun cutDark() = cut(ThemeChoice.DARK, "rack_cut_dark")
}
