package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.compile.message
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.convertPattern
import com.jaygindin.graincraft.core.design.modes
import com.jaygindin.graincraft.core.layout.BoardLayout
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** What a pattern's card shows for the design: its board, or why the board cannot be built. */
sealed interface PatternThumbnail {
  data class Board(val layout: BoardLayout) : PatternThumbnail

  /** The compiler's first error, in one line. */
  data class Unavailable(val message: String) : PatternThumbnail
}

/**
 * Compiles the design in each pattern, with the woods it has now, for the picker's cards. Each
 * compile runs on [compute], off the main thread. The last result is kept while the design (its id
 * and revision included), woods, shop profile and units stay the same, so reopening the picker
 * shows the cards at once.
 */
class PatternThumbnails(private val compute: CoroutineDispatcher) {
  private data class Inputs(
    val design: BoardDesign,
    val woods: Woods,
    val profile: ShopProfile,
    val formatter: UnitFormatter,
  )

  private var cached: Pair<Inputs, Map<PatternKind, PatternThumbnail>>? = null

  suspend fun thumbnails(
    design: BoardDesign,
    woods: Woods,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): Map<PatternKind, PatternThumbnail> {
    val inputs = Inputs(design, woods, profile, formatter)
    cached?.let { (key, result) -> if (key == inputs) return result }
    val result =
      withContext(compute) {
        PatternKind.entries.associateWith { compileAs(it, design, woods, profile, formatter) }
      }
    cached = inputs to result
    return result
  }
}

// An end-grain-only pattern is shown as it would be built: choosing it switches the board to end
// grain, so an edge-grain design is compiled as end grain for it.
private fun compileAs(
  kind: PatternKind,
  design: BoardDesign,
  woods: Woods,
  profile: ShopProfile,
  formatter: UnitFormatter,
): PatternThumbnail {
  val converted =
    design.copy(
      pattern = convertPattern(design.pattern, kind),
      grainMode = if (design.grainMode in kind.modes) design.grainMode else GrainMode.END_GRAIN,
    )
  return when (val result = DesignCompiler.compile(converted, woods, profile, formatter)) {
    is CompileResult.Ok -> PatternThumbnail.Board(result.compiled.layout)
    is CompileResult.Failed ->
      PatternThumbnail.Unavailable(result.errors.first().message(formatter))
  }
}
