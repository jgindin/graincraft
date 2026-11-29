package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test

/** The editor for each phase 2 pattern, showing its own fields under the pattern card. */
@OptIn(ExperimentalTestApi::class)
class PatternParamsScreenshotTest {
  @Test fun basketweaveLight() = editorShot("editor_f_light", PreviewExamples.f)

  @Test fun basketweaveDark() = editorShot("editor_f_dark", PreviewExamples.f, dark = true)

  @Test fun pixelGridLight() = editorShot("editor_g_light", PreviewExamples.g)

  @Test fun pixelGridDark() = editorShot("editor_g_dark", PreviewExamples.g, dark = true)

  /** Paint mode with example G's small picture. */
  @Test
  fun paintLight() =
    editorShot("editor_g_paint_light", PreviewExamples.g) {
      onNodeWithTag("centre-paint").performClick()
    }

  @Test
  fun paintDark() =
    editorShot("editor_g_paint_dark", PreviewExamples.g, dark = true) {
      onNodeWithTag("centre-paint").performClick()
    }
}
