package com.gindin.graincraft.app.screenshots

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.gindin.graincraft.app.viewer.tap
import kotlin.test.Test

/** Recording a board's cuts, and marking it as built, in both themes. */
@OptIn(ExperimentalTestApi::class)
class FinishedBoardScreenshotTest : BoardScreenshots() {
  private fun ComposeUiTest.openRecord() {
    onNodeWithTag("plan-record-wal14").performScrollTo()
    tap("plan-record-wal14")
  }

  private fun ComposeUiTest.openBuilt() {
    tap("board-menu")
    tap("board-mark-built")
  }

  @Test fun recordCuts() = desktop("board_record", inProgress, dialog = true) { openRecord() }

  @Test fun markBuilt() = desktop("board_built", inProgress, dialog = true) { openBuilt() }

  @Test fun phoneRecordCuts() = phone("board_record", inProgress, dialog = true) { openRecord() }

  @Test fun phoneMarkBuilt() = phone("board_built", inProgress, dialog = true) { openBuilt() }
}
