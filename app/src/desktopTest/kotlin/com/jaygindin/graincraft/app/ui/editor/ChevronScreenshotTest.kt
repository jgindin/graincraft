package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test

/**
 * The editor for a chevron at 45° (example E) and 30° (example E2), scrolled until the angle and
 * the edge details show.
 */
@OptIn(ExperimentalTestApi::class)
class ChevronScreenshotTest {
  @Test
  fun chevron45Light() =
    editorShot("editor_e_light", PreviewExamples.e) {
      onNodeWithTag("edge-corner").performScrollTo()
    }

  @Test
  fun chevron45Dark() =
    editorShot("editor_e_dark", PreviewExamples.e, dark = true) {
      onNodeWithTag("edge-corner").performScrollTo()
    }

  @Test
  fun chevron30Light() =
    editorShot("editor_e2_light", PreviewExamples.e2) {
      onNodeWithTag("edge-corner").performScrollTo()
    }

  @Test
  fun chevron30Dark() =
    editorShot("editor_e2_dark", PreviewExamples.e2, dark = true) {
      onNodeWithTag("edge-corner").performScrollTo()
    }
}
