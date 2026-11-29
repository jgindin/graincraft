package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test

/** The editor for each phase 2 pattern, showing its own fields under the pattern card. */
@OptIn(ExperimentalTestApi::class)
class PatternParamsScreenshotTest {
  @Test fun basketweaveLight() = editorShot("editor_f_light", PreviewExamples.f)

  @Test fun basketweaveDark() = editorShot("editor_f_dark", PreviewExamples.f, dark = true)
}
