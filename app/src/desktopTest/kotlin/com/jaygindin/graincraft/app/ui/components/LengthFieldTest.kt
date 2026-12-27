package com.jaygindin.graincraft.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import com.jaygindin.graincraft.app.testutil.press
import com.jaygindin.graincraft.app.testutil.typeText
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LengthFieldTest {
  private val host = FieldHost()

  @Test
  fun typingAFractionCommitsOnlyTheWholeOfItOnBlur() = runComposeUiTest {
    host.show(this)
    onNodeWithTag("field").requestFocus().performTextClearance()
    // "1" and "1/1" are lengths too, but not the one being typed.
    for ((i, c) in "1/16".withIndex()) {
      onNodeWithTag("field").performTextInput(c.toString())
      waitForIdle()
      assertEquals(emptyList(), host.commits)
      // Typing is never rewritten under the user's fingers.
      assertEquals(
        "1/16".take(i + 1),
        onNodeWithTag("field").fetchSemanticsNode().config[SemanticsProperties.EditableText].text,
      )
    }

    leaveField()
    assertEquals(listOf(Length.inches(0, 1, 16)), host.commits)
    assertShows("1/16\"")
  }

  @Test
  fun enterCommitsOnce() = runComposeUiTest {
    host.show(this)
    onNodeWithTag("field").typeText("1-3/4")
    onNodeWithTag("field").press(Key.Enter)
    waitForIdle()
    assertEquals(listOf(Length.inches(1, 3, 4)), host.commits)
    assertShows("1-3/4\"")

    leaveField()
    assertEquals(1, host.commits.size)
  }

  @Test
  fun theNumberPadsEnterCommitsToo() = runComposeUiTest {
    host.show(this)
    onNodeWithTag("field").typeText("2")
    onNodeWithTag("field").press(Key.NumPadEnter)
    waitForIdle()
    assertEquals(listOf(Length.inches(2)), host.commits)
  }

  @Test
  fun escapeGoesBackToTheCommittedValue() = runComposeUiTest {
    host.show(this)
    onNodeWithTag("field").typeText("2")
    onNodeWithTag("field").press(Key.Escape)
    waitForIdle()
    assertShows("1/4\"")

    leaveField()
    assertEquals(emptyList(), host.commits)
  }

  @Test
  fun escapeIsTheFieldsOnlyWhileThereIsTypingToDrop() = runComposeUiTest {
    host.show(this)
    onNodeWithTag("field").typeText("2")
    host.keysPassedOn.clear()
    onNodeWithTag("field").press(Key.Escape)
    waitForIdle()
    assertEquals(false, Key.Escape in host.keysPassedOn)

    onNodeWithTag("field").press(Key.Escape)
    waitForIdle()
    assertEquals(true, Key.Escape in host.keysPassedOn)
  }

  @Test
  fun incompleteInputShowsAnErrorAndIsNeverCommitted() = runComposeUiTest {
    host.show(this)
    onNodeWithTag("field").typeText("1-3/")
    waitForIdle()
    onNodeWithText("Not a length", substring = true).assertExists()

    // Enter leaves it there to be finished.
    onNodeWithTag("field").press(Key.Enter)
    waitForIdle()
    onNodeWithText("Not a length", substring = true).assertExists()
    onNodeWithText("1-3/").assertExists()

    leaveField()
    assertEquals(emptyList(), host.commits)
    assertShows("1/4\"")
    onNodeWithText("Not a length", substring = true).assertDoesNotExist()
  }

  @Test
  fun aFieldThatGoesAwayCommitsWhatWasTyped() = runComposeUiTest {
    host.show(this)
    onNodeWithTag("field").typeText("3")
    host.shown = false
    waitForIdle()
    assertEquals(listOf(Length.inches(3)), host.commits)
  }

  @Test
  fun retypingTheSameLengthCommitsNothing() = runComposeUiTest {
    host.show(this)
    onNodeWithTag("field").typeText("0.25")
    leaveField()
    assertEquals(emptyList(), host.commits)
    assertShows("1/4\"")
  }

  @Test
  fun showsTheValueInTheChosenUnits() = runComposeUiTest {
    host.show(this)
    assertShows("1/4\"")
  }

  @Test
  fun zeroIsRefusedWhenItIsNotAllowed() = runComposeUiTest {
    host.show(this, allowZero = false)
    onNodeWithTag("field").typeText("0")
    waitForIdle()
    onNodeWithText("more than zero", substring = true).assertExists()
    leaveField()
    assertEquals(emptyList(), host.commits)
  }
}

/** A field in a form whose button uses the length while it is still being typed. */
@OptIn(ExperimentalTestApi::class)
class LiveLengthFieldTest {
  private val host = FieldHost()

  @Test
  fun aLiveFieldHandsOverEachUsableLengthAndElseTheOneFromBefore() = runComposeUiTest {
    host.show(this, live = true)
    onNodeWithTag("field").requestFocus().performTextClearance()
    onNodeWithTag("field").performTextInput("4")
    waitForIdle()
    assertEquals(Length.inches(4), host.commits.last())
    onNodeWithTag("field").performTextInput("x")
    waitForIdle()
    assertEquals(Length.inches(0, 1, 4), host.commits.last())
  }

  @Test
  fun escapeGivesALiveFieldItsLengthBack() = runComposeUiTest {
    host.show(this, live = true)
    onNodeWithTag("field").typeText("44")
    onNodeWithTag("field").press(Key.Escape)
    waitForIdle()
    assertEquals(Length.inches(0, 1, 4), host.commits.last())
    assertShows("1/4\"")
  }
}

@OptIn(ExperimentalTestApi::class)
private class FieldHost {
  val commits = mutableListOf<Length>()
  private var value by mutableStateOf(Length.inches(0, 1, 4))
  var shown by mutableStateOf(true)
  val keysPassedOn = mutableListOf<Key>()

  /** A length field that keeps what it commits, above a button to leave it for. */
  fun show(test: ComposeUiTest, allowZero: Boolean = true, live: Boolean = false) {
    test.setContent {
      GrainCraftTheme(false) {
        Column(
          Modifier.onKeyEvent {
            if (it.type == KeyEventType.KeyDown) keysPassedOn += it.key
            false
          },
        ) {
          if (shown) {
            LengthField(
              "Kerf",
              value,
              {
                commits += it
                value = it
              },
              testTag = "field",
              allowZero = allowZero,
              live = live,
            )
          }
          Button(onClick = {}, Modifier.testTag("elsewhere")) { Text("Elsewhere") }
        }
      }
    }
  }
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.assertShows(text: String) {
  onNodeWithTag("field").assertTextEquals("Kerf", text, includeEditableText = true)
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.leaveField() {
  onNodeWithTag("elsewhere").performClick()
  waitForIdle()
}
