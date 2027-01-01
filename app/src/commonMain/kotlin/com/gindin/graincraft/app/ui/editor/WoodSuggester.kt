package com.gindin.graincraft.app.ui.editor

import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.compile.message
import com.gindin.graincraft.core.design.withWoods
import com.gindin.graincraft.core.design.woodIds
import com.gindin.graincraft.core.palette.SuggestRequest
import com.gindin.graincraft.core.palette.Suggestion
import com.gindin.graincraft.core.palette.suggestWoods
import com.gindin.graincraft.core.palette.touchWeights
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.stripsOf
import com.gindin.graincraft.core.units.UnitFormatter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

/** The board in a suggestion's woods, and whether the owner is known to have the lumber for it. */
class SuggestionPreview(val board: PatternThumbnail, val haveLumber: Boolean)

/**
 * Wood suggestions for the board in [current], and previews of it in other woods. The search and
 * each preview compile run on [compute], off the main thread, with the state, shop profile and
 * units as they are when the call starts.
 */
class WoodSuggester(
  private val compute: CoroutineDispatcher,
  private val planner: LumberPlanner,
  private val current: () -> EditorState,
  private val profile: () -> ShopProfile,
  private val formatter: () -> UnitFormatter,
) {
  /**
   * Wood combinations, best first: [pins] fixes some roles (by index) to woods, and [page] counts
   * from 0. [only], when given, limits the free roles to those woods. It is empty when there is no
   * [suggestionBoard], and when no wood allowed fits a free role.
   */
  suspend fun suggest(
    pins: Map<Int, String>,
    includeCaution: Boolean,
    page: Int,
    only: Set<String>? = null,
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
          only = only,
        ),
      )
    }
  }

  /**
   * The design built in [woods] (in role order), compiled and then planned from all of [pieces] on
   * [compute], with one shop profile for both, as the library plans a saved design. When that
   * leaves it short of lumber a longer search may find, the board comes first and comes again once
   * the search is done. Those go one at a time, as a page has many suggestions.
   */
  fun previews(woods: List<String>, pieces: List<StockPiece>): Flow<SuggestionPreview> = flow {
    val state = current()
    val design = state.design.copy(pattern = state.design.pattern.withWoods(woods))
    val shop = profile()
    val units = formatter()
    when (val result = DesignCompiler.compile(design, state.woods, shop, units)) {
      is CompileResult.Ok -> {
        val board = PatternThumbnail.Board(result.compiled.layout)
        val strips = stripsOf(result.compiled.cutList)
        val quick = planner.quickPlan(strips, pieces, shop)
        emit(SuggestionPreview(board, quick.shopping.nothingToBuy))
        if (!quick.isSettled) {
          val plan = searching.withLock { planner.plan(strips, pieces, shop) }
          emit(SuggestionPreview(board, plan.shopping.nothingToBuy))
        }
      }
      is CompileResult.Failed ->
        emit(
          SuggestionPreview(
            PatternThumbnail.Unavailable(result.errors.first().message(units)),
            haveLumber = false,
          ),
        )
    }
  }
    .flowOn(compute)

  private val searching = Mutex()
}
