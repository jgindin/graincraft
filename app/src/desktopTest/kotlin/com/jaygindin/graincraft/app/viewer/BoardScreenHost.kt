package com.jaygindin.graincraft.app.viewer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.platform.SkiaArgbImageFactory
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.diagram.LocalDiagramDispatcher
import com.jaygindin.graincraft.app.ui.editor.inchFormatter
import com.jaygindin.graincraft.app.ui.preview.LocalArgbImageFactory
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.shop.ShopProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

internal const val PHONE_WIDTH = 411
internal const val PHONE_HEIGHT = 891

/** Stripes with a red oak strip: an end-grain board with issues to show. */
internal val oak =
  PreviewExamples.a.copy(
    pattern = PatternSpec.Stripes(listOf(Strip("red-oak", inch(6)), Strip("hard-maple", inch(6)))),
  )

/** Shows [design] in a board screen of [width] × [height], a phone unless told otherwise. */
@OptIn(ExperimentalTestApi::class)
internal fun board(
  design: BoardDesign,
  dark: Boolean = false,
  onBack: (() -> Unit)? = {},
  onPrint: () -> Unit = {},
  width: Int = PHONE_WIDTH,
  height: Int = PHONE_HEIGHT,
  check: ComposeUiTest.() -> Unit,
) =
  runDesktopComposeUiTest(width, height) {
    val viewModel =
      BoardViewModel(
        load = { design },
        outsideChanges = MutableStateFlow(0),
        woods = MutableStateFlow(PreviewExamples.woods),
        profile = MutableStateFlow(ShopProfile()),
        formatter = MutableStateFlow(inchFormatter),
        compileDispatcher = Dispatchers.Unconfined,
      )
    setContent {
      GrainCraftTheme(dark) {
        CompositionLocalProvider(
          LocalUnitFormatter provides inchFormatter,
          LocalArgbImageFactory provides SkiaArgbImageFactory,
          LocalDiagramDispatcher provides Dispatchers.Unconfined,
        ) {
          BoardScreen(
            viewModel,
            onBack = onBack,
            onPrint = onPrint,
          )
        }
      }
    }
    waitForIdle()
    check()
  }

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.open(tab: String) {
  onNodeWithTag("tab-$tab").performClick()
  waitForIdle()
}
