package com.gindin.graincraft.app.screenshots

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.showCuts
import com.gindin.graincraft.app.viewer.tap
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.Rack
import kotlin.test.Test

/** Starting a board, and its Lumber tab from then on, in both themes. */
@OptIn(ExperimentalTestApi::class)
class StartedBoardScreenshotTest : BoardScreenshots() {
  private val free = Rack(PlanLumber.w + WAL_15)

  private fun ComposeUiTest.openStart() {
    tap("board-start")
    tap("start-piece-wal9")
  }

  @Test fun startDialog() = desktop("board_start", free, dialog = true) { openStart() }

  @Test fun inProgress() = desktop("board_in_progress", inProgress) { showCuts(PlanLumber.wal14) }

  /** The board was made an inch longer since it was started. */
  @Test
  fun anEarlierVersion() {
    val longer = a.copy(finished = a.finished.copy(length = a.finished.length + inch(1)))
    desktop("board_stale", inProgress, design = longer) {}
  }

  @Test fun phoneStartDialog() = phone("board_start", free, dialog = true) { openStart() }

  @Test fun phoneInProgress() = phone("board_in_progress", inProgress)
}

private val WAL_15 =
  PlanLumber.wal14.copy(id = "wal15", label = PieceLabel("WAL", listOf(15)), location = "bin 2")
