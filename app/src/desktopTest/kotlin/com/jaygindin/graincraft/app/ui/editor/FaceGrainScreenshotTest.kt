package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test

/** The editor for the face-grain examples: stripes, and a bookmatch with its fields. */
@OptIn(ExperimentalTestApi::class)
class FaceGrainScreenshotTest {
  @Test fun faceStripesLight() = editorShot("editor_face_g_light", PreviewExamples.faceG)

  @Test fun faceStripesDark() = editorShot("editor_face_g_dark", PreviewExamples.faceG, dark = true)

  /** Scrolled to the end of the bookmatch's fields. */
  @Test
  fun bookmatchLight() =
    editorShot("editor_face_h_light", PreviewExamples.faceH) {
      onNodeWithTag("suggest-woods").performScrollTo()
    }

  @Test
  fun bookmatchDark() =
    editorShot("editor_face_h_dark", PreviewExamples.faceH, dark = true) {
      onNodeWithTag("suggest-woods").performScrollTo()
    }
}
