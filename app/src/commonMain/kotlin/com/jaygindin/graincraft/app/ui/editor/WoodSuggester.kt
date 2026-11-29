package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.CompiledDesign
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.compile.message
import com.jaygindin.graincraft.core.design.withWoods
import com.jaygindin.graincraft.core.design.woodIds
import com.jaygindin.graincraft.core.palette.SuggestRequest
import com.jaygindin.graincraft.core.palette.Suggestion
import com.jaygindin.graincraft.core.palette.suggestWoods
import com.jaygindin.graincraft.core.palette.touchWeights
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.UnitFormatter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Sets the pattern's woods in role order (the order [woodIds] reports) as one undo step; the roles
 * of a list shorter than the pattern's keep the woods they have.
 */
fun EditorViewModel.applyWoods(woods: List<String>) {
  edit { it.copy(pattern = it.pattern.withWoods(woods)) }
}

/**
 * The compiled board suggestions read their roles and touches from, while it is the design as it is
 * now. Right after an edit the latest compile is still the previous design's, and a pattern or
 * grain switch changes the roles, so until the new compile lands there is none.
 */
val EditorState.suggestionBoard: CompiledDesign?
  get() =
    (compile as? CompileResult.Ok)?.compiled?.takeIf {
      it.design.pattern == design.pattern && it.design.grainMode == design.grainMode
    }

/**
 * Wood suggestions for the board in [current], and previews of it in other woods. The search and
 * each preview compile run on [compute], off the main thread, with the state, shop profile and
 * units as they are when the call starts.
 */
class WoodSuggester(
  private val compute: CoroutineDispatcher,
  private val current: () -> EditorState,
  private val profile: () -> ShopProfile,
  private val formatter: () -> UnitFormatter,
) {
  /**
   * Wood combinations, best first: [pins] fixes some roles (by index) to woods, and [page] counts
   * from 0. It is empty when there is no [suggestionBoard], and when the pins leave no wood that
   * fits a free role.
   */
  suspend fun suggest(
    pins: Map<Int, String>,
    includeCaution: Boolean,
    page: Int,
  ): List<Suggestion> {
    val state = current()
    val compiled = state.suggestionBoard ?: return emptyList()
    return withContext(compute) {
      suggestWoods(
        SuggestRequest(
          roles = compiled.build.roles,
          weights = touchWeights(compiled.layout),
          mode = state.design.grainMode,
          woods = state.woods,
          pins = pins,
          includeCaution = includeCaution,
          page = page,
        ),
      )
    }
  }

  /** The design built in [woods] (in role order), compiled on [compute]. */
  suspend fun preview(woods: List<String>): PatternThumbnail {
    val state = current()
    val design = state.design.copy(pattern = state.design.pattern.withWoods(woods))
    val shop = profile()
    val units = formatter()
    return withContext(compute) {
      when (val result = DesignCompiler.compile(design, state.woods, shop, units)) {
        is CompileResult.Ok -> PatternThumbnail.Board(result.compiled.layout)
        is CompileResult.Failed ->
          PatternThumbnail.Unavailable(result.errors.first().message(units))
      }
    }
  }
}
