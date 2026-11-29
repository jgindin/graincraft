package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.core.design.Cell
import com.jaygindin.graincraft.core.design.PatternSpec
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WIDE = 1400
private const val TALL = 900

/**
 * A grid file whose cells do not match its size, or that paints with a wood its palette lacks: the
 * editor shows why it can't be built and offers no painting or resizing, which would index cells
 * that are not there.
 */
@OptIn(ExperimentalTestApi::class)
class BrokenGridTest {
  private val g = PreviewExamples.g.pattern as PatternSpec.PixelGrid
  private val short = PreviewExamples.g.copy(pattern = g.copy(cells = g.cells.dropLast(1)))
  private val unpainted = PreviewExamples.g.copy(pattern = g.copy(cells = g.cells.dropLast(1) + 7))

  @Test
  fun aGridWithTooFewCellsShowsItsErrorAndNoPaint() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(short) {
        awaitTag("compile-error")
        assertEquals(
          "The pixel grid has 79 cells but needs 80, one for each column of each row.",
          textOf("grid-error"),
        )
        onNodeWithTag("centre-paint").assertDoesNotExist()
        onNodeWithTag("grid-columns").assertDoesNotExist()
        onNodeWithTag("grid-rows").assertDoesNotExist()
        onNodeWithTag("grid-edit-picture").assertDoesNotExist()
      }
    }

  @Test
  fun aCellOutsideThePaletteShowsItsErrorAndNoPaint() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(unpainted) {
        awaitTag("grid-error")
        onNodeWithTag("centre-paint").assertDoesNotExist()
        onNodeWithTag("grid-columns").assertDoesNotExist()
      }
    }

  @Test
  fun gridEditsLeaveABrokenGridAlone() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(short) { editor ->
        val vm = editor.viewModel
        runOnIdle {
          assertEquals(0, vm.paintedCellsLost(4, 4))
          vm.resizeGrid(4, 4)
          vm.pick(Cell(7, 9))
          vm.fill(Cell(7, 9))
          vm.beginStroke()
          vm.paintCells(listOf(Cell(7, 9)))
          vm.endStroke()
        }
        waitForIdle()
        assertEquals(short.pattern, vm.state.value.design.pattern)
      }
    }
}
