package com.jaygindin.graincraft.app.ui.diagram

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.testutil.InstantDiagrams
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import com.jaygindin.graincraft.core.guide.Diagram
import com.jaygindin.graincraft.core.guide.DiagramElement
import com.jaygindin.graincraft.core.wood.Rgb
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DiagramCanvasArcTest {
  @Test
  fun drawsAnArcOverItsBoardAsTheCurveBows() {
    val fill = Rgb.hex("#5C4033")
    val diagram =
      Diagram(
        4.0,
        2.0,
        listOf(
          DiagramElement.Box(0.5, 0.5, 3.0, 1.0, fill, null),
          DiagramElement.Arc(0.5, 0.5, 3.0, 1.0, heartUp = false, fill = fill),
        ),
      )
    runDesktopComposeUiTest(800, 900) {
      setContent {
        GrainCraftTheme(dark = false) {
          InstantDiagrams { DiagramCanvas(diagram, Modifier.width(400.dp)) }
        }
      }
      waitForIdle()
      val image = onNodeWithTag("diagram-canvas").captureToImage()
      val pixels = image.toPixelMap()
      val perInch = image.width / diagram.width
      // Whether anything is drawn over the wood within 2 px of the point.
      fun drawn(x: Double, y: Double) =
        (-2..2).any {
          pixels[(x * perInch).toInt(), (y * perInch).toInt() + it] != Color(fill.argb)
        }
      assertTrue(drawn(2.0, 0.75), "the arc's apex, near the top")
      assertFalse(drawn(2.0, 1.25), "nothing under the apex, as a heart-up arc would have")
    }
  }
}
