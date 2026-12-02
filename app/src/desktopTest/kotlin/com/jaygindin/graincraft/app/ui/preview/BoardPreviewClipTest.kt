package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.editor.Finish
import kotlin.test.Test
import kotlin.test.assertEquals

/** A zoomed board stays inside the preview's pane instead of drawing over its neighbours. */
@OptIn(ExperimentalTestApi::class)
class BoardPreviewClipTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val marker = Color(0xFFFF00FF)

  @Test
  fun aZoomedBoardDoesNotDrawBesideThePreview() =
    runDesktopComposeUiTest(1000, 772) {
      setContent {
        PreviewHost {
          Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(200.dp).fillMaxHeight().background(marker))
            BoardPreview(
              layout = a.layout,
              woods = PreviewExamples.woods,
              finish = Finish.RAW,
              edges = a.design.edges,
              target = a.design.finished,
              showDimensions = false,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }
      waitForIdle()
      repeat(12) { onNodeWithTag("preview-zoom-in").performClick() }
      waitForIdle()
      val pixels = onRoot().captureToImage().toPixelMap()
      val width = (200 * density.density).toInt()
      for (y in 0 until pixels.height step 7) {
        for (x in 0 until width) {
          assertEquals(marker, pixels[x, y], "pixel ($x, $y) beside the preview")
        }
      }
    }
}
