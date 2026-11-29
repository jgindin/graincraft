package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test

/** The editor for tumbling cubes (example D), scrolled to the cube edge. */
@OptIn(ExperimentalTestApi::class)
class CubesScreenshotTest {
  @Test
  fun cubesLight() =
    editorShot("editor_d_light", PreviewExamples.d) {
      onNodeWithTag("cubes-edge").performScrollTo()
    }

  @Test
  fun cubesDark() =
    editorShot("editor_d_dark", PreviewExamples.d, dark = true) {
      onNodeWithTag("cubes-edge").performScrollTo()
    }
}
