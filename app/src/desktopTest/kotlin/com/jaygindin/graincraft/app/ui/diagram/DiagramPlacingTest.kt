package com.jaygindin.graincraft.app.ui.diagram

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler

/** A diagram's labels are placed on the diagram dispatcher, never in composition. */
@OptIn(ExperimentalTestApi::class)
class DiagramPlacingTest {
  @Test
  fun placesLabelsOnTheDiagramDispatcherNotInComposition() {
    val compiled = PreviewExamples.compile(PreviewExamples.a)
    val diagram = assertNotNull(compiled.stages.firstNotNullOfOrNull { it.diagram })
    val scheduler = TestCoroutineScheduler()
    runDesktopComposeUiTest(800, 900) {
      setContent {
        GrainCraftTheme(dark = false) {
          CompositionLocalProvider(
            LocalDiagramDispatcher provides StandardTestDispatcher(scheduler),
          ) {
            DiagramCanvas(diagram, Modifier.width(600.dp))
          }
        }
      }
      waitForIdle()
      // Nothing is drawn until the dispatcher has run the placing.
      onNodeWithTag("diagram-canvas").assertDoesNotExist()
      scheduler.advanceUntilIdle()
      waitForIdle()
      onNodeWithTag("diagram-canvas").assertExists()
    }
  }
}
