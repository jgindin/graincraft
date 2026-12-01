package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewHost
import com.jaygindin.graincraft.core.guide.StageKind
import com.jaygindin.graincraft.core.guide.StageStep
import kotlin.test.Test
import kotlin.test.assertNotNull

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
}
