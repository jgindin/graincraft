package com.jaygindin.graincraft.app

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.graincraft_studio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.jetbrains.compose.resources.painterResource

/** The window icon is the app's own 256 px board image, the one the .deb ships. */
@OptIn(ExperimentalTestApi::class)
class WindowIconTest {
  @Test
  fun theWindowIconResourceIsTheBoardImage() = runDesktopComposeUiTest {
    var icon: Painter? = null
    setContent { icon = painterResource(Res.drawable.graincraft_studio) }
    waitForIdle()
    assertEquals(Size(256f, 256f), assertNotNull(icon).intrinsicSize)
  }
}
