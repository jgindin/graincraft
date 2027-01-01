package com.gindin.graincraft.app.viewer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.platform.SkiaArgbImageFactory
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.diagram.LocalDiagramDispatcher
import com.gindin.graincraft.app.ui.editor.inchFormatter
import com.gindin.graincraft.app.ui.lumber.BoardLumber
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.LocalArgbImageFactory
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.StockPiece
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal const val PHONE_WIDTH = 411
internal const val PHONE_HEIGHT = 891

/** Stripes with a red oak strip: an end-grain board with issues to show. */
internal val oak =
  PreviewExamples.a.copy(
    pattern = PatternSpec.Stripes(listOf(Strip("red-oak", inch(6)), Strip("hard-maple", inch(6)))),
  )

/**
 * Shows [design] over a rack of [pieces] in a board screen of [width] × [height], a phone unless
 * told otherwise.
 */
@OptIn(ExperimentalTestApi::class)
internal fun board(
  design: BoardDesign,
  dark: Boolean = false,
  onBack: (() -> Unit)? = {},
  onPrint: () -> Unit = {},
  width: Int = PHONE_WIDTH,
  height: Int = PHONE_HEIGHT,
  pieces: List<StockPiece> = emptyList(),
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
    val boardLumber =
      BoardLumber(
        sharedRack(storeWith(pieces)),
        viewModel.state.map {
          ((it as? BoardUiState.Ready)?.compile as? CompileResult.Ok)?.compiled
        },
        MutableStateFlow(ShopProfile()),
        MutableStateFlow(PreviewExamples.woods),
        MutableStateFlow(inchFormatter),
        Dispatchers.Unconfined,
      )
    setContent {
      val lumber by boardLumber.state.collectAsState()
      GrainCraftTheme(dark) {
        CompositionLocalProvider(
          LocalUnitFormatter provides inchFormatter,
          LocalArgbImageFactory provides SkiaArgbImageFactory,
          LocalDiagramDispatcher provides Dispatchers.Unconfined,
        ) {
          BoardScreen(
            viewModel,
            lumber,
            onPieceDetails = {},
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
