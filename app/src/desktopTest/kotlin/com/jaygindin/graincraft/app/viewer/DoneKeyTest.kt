package com.jaygindin.graincraft.app.viewer

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import com.jaygindin.graincraft.app.testutil.FakePlatform
import kotlin.test.Test

/** Desktop key presses do not go this way: only an on-screen keyboard has a Done key. */
@OptIn(ExperimentalTestApi::class)
class DoneKeyTest {
  private fun shop(check: ComposeUiTest.() -> Unit) =
    viewer(PHONE, FakePlatform(), turns = false) {
      tap("nav-shop")
      check()
    }

  @Test
  fun theKeyboardsDoneKeyCommitsAShopLength() = shop {
    onNodeWithTag("shop-kerf").performScrollTo().requestFocus()
    onNodeWithTag("shop-kerf").performTextReplacement("3/16")
    onNodeWithTag("shop-kerf").performImeAction()
    waitForIdle()
    onNodeWithTag("shop-kerf").assertIsNotFocused().assertTextContains("3/16\"")
  }

  @Test
  fun theDoneKeyKeepsALengthThatIsNotFinished() = shop {
    onNodeWithTag("shop-kerf").performScrollTo().requestFocus()
    onNodeWithTag("shop-kerf").performTextReplacement("3/")
    onNodeWithTag("shop-kerf").performImeAction()
    waitForIdle()
    onNodeWithTag("shop-kerf").assertIsFocused().assertTextContains("3/")
  }

  @Test
  fun theDoneKeyCommitsAShopPercentage() = shop {
    onNodeWithTag("shop-millingWaste").performScrollTo().requestFocus()
    onNodeWithTag("shop-millingWaste").performTextReplacement("33")
    onNodeWithTag("shop-millingWaste").performImeAction()
    waitForIdle()
    onNodeWithTag("shop-millingWaste")
      .assertIsNotFocused()
      .assertTextContains("33", substring = true)
  }
}
