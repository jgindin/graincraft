package com.gindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.ui.lumber.OpenPieces
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.lumberFor
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewHost
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.guide.StageKind
import com.gindin.graincraft.core.guide.StageStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class BuildTabTest {
  @Test
  fun tableStepShowsEveryCellVerbatim() {
    val compiled = PreviewExamples.compile(PreviewExamples.a)
    val stage = compiled.stages.first()
    val table =
      StageStep.Table(
        "Glue these.",
        listOf("Strip", "Wood"),
        listOf(listOf("1", "Black & <b>, Walnut | x"), listOf("2", "Maple")),
      )
    // Alone, so the guide's own tables do not share the test tags.
    val withTable = compiled.copy(stages = listOf(stage.copy(steps = listOf(table))))
    runDesktopComposeUiTest(1280, 1600) {
      setContent { PreviewHost { BuildTab(withTable, Modifier.fillMaxSize()) } }
      onNodeWithTag("step-table").assertExists()
      onNodeWithTag("step-table-row-0")
        .assertTextContains("Black & <b>, Walnut | x", substring = true)
      onNodeWithTag("step-table-row-1").assertTextContains("Maple", substring = true)
      onNodeWithTag("step-table-row-2").assertDoesNotExist()
      onNodeWithText("Glue these.").assertExists()
    }
  }

  @Test
  fun glueUpLegendIsDrawnUnderItsDiagram() {
    val compiled = PreviewExamples.compile(PreviewExamples.a)
    val glue = compiled.stages.first { it.kind == StageKind.GLUE_PANELS }
    val names = assertNotNull(glue.diagram).legend.map { it.name }
    runDesktopComposeUiTest(1280, 1600) {
      setContent { PreviewHost { BuildTab(compiled, Modifier.fillMaxSize()) } }
      names.forEachIndexed { i, name -> onNodeWithTag("legend-$i").assertTextContains(name) }
    }
  }

  /** Every cell's left edge, by column: the header's first, then each row's. */
  private fun ComposeUiTest.columnStarts(table: StageStep.Table): List<List<Float>> =
    table.columns.indices.map { c ->
      (listOf("step-table-header-$c") + table.rows.indices.map { "step-table-cell-$it-$c" }).map {
        onNodeWithTag(it, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
      }
    }

  private fun ComposeUiTest.assertColumnsLineUp(table: StageStep.Table) {
    for ((c, starts) in columnStarts(table).withIndex()) {
      assertTrue(starts.all { it == starts.first() }, "column ${table.columns[c]}: $starts")
    }
  }

  @Test
  fun everyColumnStartsAtOneEdgeInTheHeaderAndEveryRow() {
    val compiled = PreviewExamples.compile(PreviewExamples.a)
    val table =
      StageStep.Table(
        "Glue these.",
        listOf("Strip", "Wood", "Width"),
        listOf(listOf("1", "Black Walnut", "1\""), listOf("17", "Hard Maple", "1-1/2\"")),
      )
    val withTable =
      compiled.copy(stages = listOf(compiled.stages.first().copy(steps = listOf(table))))
    runDesktopComposeUiTest(800, 1600) {
      setContent { PreviewHost { BuildTab(withTable, Modifier.width(RESULTS_PANE_WIDTH)) } }
      assertColumnsLineUp(table)
    }
  }

  @Test
  fun theMillTableOfDLinesUp() {
    val compiled = PreviewExamples.compile(PreviewExamples.d)
    val stage = compiled.stages.first { s -> s.steps.any { it is StageStep.Table } }
    val table = stage.steps.filterIsInstance<StageStep.Table>().first()
    assertTrue(table.columns.first() == "Parts" && table.rows.size > 2, table.toString())
    val one = compiled.copy(stages = listOf(stage.copy(steps = listOf(table))))
    runDesktopComposeUiTest(800, 1600) {
      setContent { PreviewHost { BuildTab(one, Modifier.width(RESULTS_PANE_WIDTH)) } }
      assertColumnsLineUp(table)
    }
  }

  /** While an edit is planned, the plan at hand is still the last design's. */
  @Test
  fun theGuideOfAnotherCompileIsNotUsed() {
    val compiled = PreviewExamples.compile(PreviewExamples.a)
    for ((planned, names) in listOf(compiled to true, compiled.copy() to false)) {
      runDesktopComposeUiTest(1280, 1600) {
        val lumber = lumberFor(planned, storeWith(PlanLumber.w))
        setContent {
          PreviewHost {
            ResultContent(
              EditorTab.BUILD,
              CompileResult.Ok(compiled),
              PreviewExamples.woods,
              compiled,
              emptyList(),
              lumber,
              OpenPieces(remember { mutableStateOf(emptySet()) }),
              board = null,
              Modifier.fillMaxSize(),
            )
          }
        }
        assertEquals(names, "WAL 14" in allText())
      }
    }
  }
}
