package com.jaygindin.graincraft.app.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the board screen shows. */
sealed interface BoardUiState {
  data object Loading : BoardUiState

  /** The design's file is not there, or cannot be read. */
  data object Gone : BoardUiState

  /** @property woods the user's woods plus the design's embedded custom woods. */
  data class Ready(val design: BoardDesign, val compile: CompileResult, val woods: Woods) :
    BoardUiState
}

/**
 * One design to look at, compiled again whenever the woods, shop profile or units change. It is
 * given a way to load the design and none to save it, so looking at a board can never change it.
 *
 * @param compileDispatcher where compiling runs, off the main thread.
 * @param compile the compiler; tests record its calls.
 */
class BoardViewModel(
  load: suspend () -> BoardDesign?,
  woods: StateFlow<Woods>,
  profile: StateFlow<ShopProfile>,
  formatter: StateFlow<UnitFormatter>,
  compileDispatcher: CoroutineDispatcher = Dispatchers.Default,
  scope: CoroutineScope? = null,
  compile: (BoardDesign, Woods, ShopProfile, UnitFormatter) -> CompileResult =
    DesignCompiler::compile,
) : ViewModel() {
  private val mutable = MutableStateFlow<BoardUiState>(BoardUiState.Loading)
  val state: StateFlow<BoardUiState> = mutable.asStateFlow()

  init {
    (scope ?: viewModelScope).launch {
      val design = load()
      if (design == null) {
        mutable.value = BoardUiState.Gone
        return@launch
      }
      combine(woods, profile, formatter, ::Triple).collectLatest { (woods, profile, formatter) ->
        val known = woods.withExtra(design.embeddedCustomWoods)
        val result = withContext(compileDispatcher) { compile(design, woods, profile, formatter) }
        mutable.value = BoardUiState.Ready(design, result, known)
      }
    }
  }
}
