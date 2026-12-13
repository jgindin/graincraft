package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.Examples.inch
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.Woods

/** Shared by the picture tests: the sizes (length by width) that stress fitting a motif. */
internal val pictureSizes =
  listOf(
    inch(6) to inch(4),
    inch(36) to inch(4),
    inch(6) to inch(24),
    inch(36) to inch(24),
    inch(16) to inch(12),
    inch(13, 1, 16) to inch(7, 3, 8),
    inch(36) to inch(7, 1, 8),
    inch(16, 1, 2) to inch(12),
  )

internal fun pictureBoard(size: Pair<Length, Length>) =
  Dimensions(size.first, size.second, inch(1, 1, 2))

internal fun compileGrid(grid: PatternSpec.PixelGrid, size: Pair<Length, Length>): CompileResult =
  DesignCompiler.compile(
    Examples.design(GrainMode.END_GRAIN, pictureBoard(size), grid),
    Woods(emptyList()),
    ShopProfile(),
    Examples.fmt,
  )

internal fun motifCellCount(motif: Motif) = motif.rows.sumOf { row -> row.count { it == 'X' } }

/** How much of the board the scaled motif in [grid] spans in its tighter direction. */
internal fun pictureFill(motif: Motif, grid: PatternSpec.PixelGrid): Double {
  val scale = kotlin.math.sqrt(grid.cells.count { it == 1 }.toDouble() / motifCellCount(motif))
  return maxOf(scale * motif.width / grid.rows, scale * motif.height / grid.columns)
}
