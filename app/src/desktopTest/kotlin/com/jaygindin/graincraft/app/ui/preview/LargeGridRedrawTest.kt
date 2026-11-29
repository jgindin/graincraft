package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.jaygindin.graincraft.app.platform.SkiaArgbImageFactory
import com.jaygindin.graincraft.app.ui.editor.Finish
import com.jaygindin.graincraft.app.ui.editor.inchFormatter
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.EdgeTreatments
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * A painted grid gives every strip of every panel its own texture, thousands of them, so the
 * preview's cache must hold them all: a redraw for a hover then renders none again.
 */
class LargeGridRedrawTest {
  private class CountingFactory : ArgbImageFactory {
    var created = 0

    override fun create(argb: IntArray, width: Int, height: Int): ImageBitmap {
      created++
      return SkiaArgbImageFactory.create(argb, width, height)
    }
  }

  private val colors =
    BoardPreviewColors(Color.Gray, Color.Black, Color.Black, Color.Black, Color.White)

  /** A random [columns] × [rows] grid in four woods, [width] wide, ready to draw. */
  private fun pieces(columns: Int, rows: Int, width: Length): Pair<List<PreparedPiece>, Size> {
    val random = Random(1)
    val palette = listOf("hard-maple", "black-walnut", "american-cherry", "white-oak")
    val grid =
      PatternSpec.PixelGrid(columns, rows, palette, List(columns * rows) { random.nextInt(4) })
    val cell = width / columns
    val design =
      PreviewExamples.g.copy(
        pattern = grid,
        finished = Dimensions(cell * rows, width, Length.inches(1, 1, 2)),
      )
    val woods = Woods(emptyList())
    val compiled =
      assertIs<CompileResult.Ok>(
          DesignCompiler.compile(design, woods, ShopProfile(), inchFormatter),
        )
        .compiled
    val layout = compiled.layout
    val board = Size(layout.size.length.inches.toFloat(), layout.size.width.inches.toFloat())
    return prepareBoard(layout, woods, Finish.RAW) to board
  }

  private fun draw(
    pieces: List<PreparedPiece>,
    board: Size,
    cache: TextureCache,
    hovered: PreparedPiece?,
  ) {
    val viewport = Size(1280f, 800f)
    val image = ImageBitmap(viewport.width.toInt(), viewport.height.toInt())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), viewport) {
      val transform = PreviewTransform.fit(board, viewport)
      drawBoard(pieces, board, EdgeTreatments(), transform, cache, colors)
      hovered?.let { drawHover(it, board, EdgeTreatments(), transform, colors) }
    }
  }

  @Test
  fun aHoverRedrawRendersNoTextures() {
    val (pieces, board) = pieces(48, 64, Length.inches(12))
    val factory = CountingFactory()
    val cache = TextureCache(factory)
    draw(pieces, board, cache, hovered = null)
    val first = factory.created
    assertTrue(first > 2_000, "$first textures")
    draw(pieces, board, cache, hovered = pieces[pieces.size / 2])
    assertEquals(first, factory.created)
  }
}
