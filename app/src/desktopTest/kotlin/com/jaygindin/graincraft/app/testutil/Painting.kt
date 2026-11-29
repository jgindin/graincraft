package com.jaygindin.graincraft.app.testutil

import com.jaygindin.graincraft.app.ui.editor.EditorViewModel
import com.jaygindin.graincraft.app.ui.editor.editor
import com.jaygindin.graincraft.app.ui.library.sampleDesign
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.test.TestScope

/**
 * An end-grain design whose pixel grid is [rows], one digit per cell (the palette index), top row
 * first.
 */
fun gridDesign(vararg rows: String, palette: List<String> = listOf("a", "b", "c")): BoardDesign =
  sampleDesign("d1", "Board")
    .copy(
      grainMode = GrainMode.END_GRAIN,
      pattern =
        PatternSpec.PixelGrid(
          rows[0].length,
          rows.size,
          palette,
          rows.flatMap { r -> r.map { it - '0' } },
        ),
    )

/** An editor on virtual time showing [gridDesign]. */
fun TestScope.painter(
  vararg rows: String,
  palette: List<String> = listOf("a", "b", "c"),
  compiles: CompileCounter = CompileCounter(),
): EditorViewModel = editor(gridDesign(*rows, palette = palette), compile = compiles::compile)

val EditorViewModel.pixelGrid: PatternSpec.PixelGrid
  get() = state.value.design.pattern as PatternSpec.PixelGrid

/** The grid's rows as digits, as [gridDesign] takes them. */
val EditorViewModel.cells: List<String>
  get() = pixelGrid.cells.chunked(pixelGrid.columns).map { it.joinToString("") }

/** The real compiler, counting how often it is asked; the editor may call it from any thread. */
class CompileCounter {
  private val calls = AtomicInteger()

  val count: Int
    get() = calls.get()

  fun compile(
    design: BoardDesign,
    woods: Woods,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): CompileResult {
    calls.incrementAndGet()
    return DesignCompiler.compile(design, woods, profile, formatter)
  }
}
