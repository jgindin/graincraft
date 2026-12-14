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

/** Every picture's motifs by name, the finer star's as well. */
internal val pictureMotifs: List<Pair<String, Motif>> =
  PixelPicture.entries.flatMap { picture ->
    listOfNotNull(
      picture.name to picture.motif,
      picture.finer?.let { "${picture.name} finer" to it },
    )
  }

/** A motif fitted to one of the sweep sizes it fits (see [motifFits]). */
internal class SweptPicture(
  val name: String,
  val motif: Motif,
  val size: Pair<Length, Length>,
  val grid: PatternSpec.PixelGrid,
)

/** Every motif fitted to every sweep size it fits. */
internal fun sweptPictures(palette: List<String>): List<SweptPicture> =
  pictureMotifs.flatMap { (name, motif) ->
    pictureSizes
      .filter { motifFits(motif, pictureBoard(it)) }
      .map { SweptPicture(name, motif, it, fitMotif(motif, pictureBoard(it), palette)) }
  }
