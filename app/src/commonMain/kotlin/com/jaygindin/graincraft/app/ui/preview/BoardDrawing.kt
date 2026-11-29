package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import com.jaygindin.graincraft.core.design.EdgeTreatments
import com.jaygindin.graincraft.core.design.JuiceGroove
import com.jaygindin.graincraft.core.design.fitsOn
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

private val MISSING_WOOD = Color.Gray

/** No texture side is rendered longer than this, so a long strip at high zoom stays affordable. */
private const val MAX_TEXTURE_SIDE = 2048f
private const val MIN_TEXTURE_PPI = 16f

/** How dark the gaps between pieces read: as glue lines, not as the background showing through. */
private const val GLUE_ALPHA = 0.45f
private const val GLUE_LINE_ALPHA = 0.18f
private const val GLUE_LINE_WIDTH = 0.6f
private const val HOVER_FILL_ALPHA = 0.16f
private const val HOVER_STROKE_ALPHA = 0.8f
private const val GROOVE_FILL_ALPHA = 0.4f
private const val GROOVE_EDGE_ALPHA = 1f
private const val GROOVE_LIGHT_ALPHA = 0.35f
private const val GROOVE_EDGE_WIDTH = 1.5f
private const val SHADOW_LAYERS = 6
private const val SHADOW_ALPHA = 0.035f
private const val SHADOW_DROP = 1.2f
private const val OUTLINE_WIDTH = 1f

/**
 * Lays an axis-aligned piece's texture image, [ppi] pixels to the inch, on its frame in board
 * inches. The image's axes are its strip's, so it goes on under the piece's own quarter turn or
 * mirror: each board axis the turn runs backwards along starts from the frame's far side, and a
 * strip whose x runs across the board is transposed. A turned cell shows its rings exactly as the
 * wood lies.
 */
internal fun PreparedPiece.imageToBoard(ppi: Float): Affine2 {
  val t = piece.transform
  val s = 1.0 / ppi
  val left = frame.left + if (t.a + t.b < 0.0) frame.width else 0f
  val top = frame.top + if (t.c + t.d < 0.0) frame.height else 0f
  return Affine2(t.a * s, t.b * s, t.c * s, t.d * s, left.toDouble(), top.toDouble())
}

/** The same mapping as a Compose [Matrix], whose `[i, j]` is the input axis i's share of j. */
internal fun Affine2.toMatrix(): Matrix =
  Matrix().apply {
    this[0, 0] = a.toFloat()
    this[1, 0] = b.toFloat()
    this[3, 0] = tx.toFloat()
    this[0, 1] = c.toFloat()
    this[1, 1] = d.toFloat()
    this[3, 1] = ty.toFloat()
  }

private fun PreviewTransform.path(points: List<Offset>): Path =
  Path().apply {
    points.forEachIndexed { i, p ->
      val s = toScreen(p)
      if (i == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
    }
    close()
  }

private fun Float.toLength(): Length = Length.inchesApprox(toDouble())

/**
 * A corner radius larger than the rect allows, or a rect with no area, is clamped, never thrown.
 */
private fun roundRect(rect: Rect, radius: Float): RoundRect {
  val r = radius.coerceIn(0f, max(0f, min(rect.width, rect.height) / 2f))
  return RoundRect(rect, CornerRadius(r))
}

/** Draws the board: a soft shadow, the textured pieces, the juice groove and the outline. */
internal fun DrawScope.drawBoard(
  pieces: List<PreparedPiece>,
  board: Size,
  edges: EdgeTreatments,
  transform: PreviewTransform,
  cache: TextureCache,
  colors: BoardPreviewColors,
  hovered: PreparedPiece?,
) {
  if (board.width <= 0f || board.height <= 0f) return
  val scale = transform.scale
  val rect =
    Rect(transform.toScreen(Offset.Zero), transform.toScreen(Offset(board.width, board.height)))
  val shape = roundRect(rect, edges.cornerRadius.inches.toFloat() * scale)
  val outlinePx = OUTLINE_WIDTH * density

  for (i in 1..SHADOW_LAYERS) {
    val spread = i * density
    val drop = SHADOW_DROP * i * density
    drawPath(
      Path().apply {
        addRoundRect(
          roundRect(rect.inflate(spread).translate(0f, drop), shape.topLeftCornerRadius.x + spread),
        )
      },
      colors.shadow.copy(alpha = SHADOW_ALPHA),
    )
  }

  val boardPath = Path().apply { addRoundRect(shape) }
  clipPath(boardPath) {
    drawRect(colors.shadow.copy(alpha = GLUE_ALPHA), rect.topLeft, rect.size)
    val ppi = bucketPixelsPerInch(scale)
    val visible = Rect(Offset.Zero, size)
    // Only pieces on screen need their textures rendered, which matters when zoomed far in.
    for (p in pieces) {
      val bounds =
        Rect(transform.toScreen(p.frame.topLeft), transform.toScreen(p.frame.bottomRight))
      if (bounds.overlaps(visible)) drawPiece(p, transform, ppi, cache)
    }
    for (p in pieces) {
      drawPath(
        transform.path(p.polygon),
        colors.shadow.copy(alpha = GLUE_LINE_ALPHA),
        style = Stroke(GLUE_LINE_WIDTH * density),
      )
    }
    hovered?.let {
      val path = transform.path(it.polygon)
      drawPath(path, colors.highlight.copy(alpha = HOVER_FILL_ALPHA))
      drawPath(path, colors.highlight.copy(alpha = HOVER_STROKE_ALPHA), style = Stroke(2 * density))
    }
    // The live edges can be ahead of the last compiled board, so the fit is checked here too;
    // the compiler's warning tells the user why the groove is missing.
    edges.juiceGroove
      ?.takeIf { it.fitsOn(board.width.toLength(), board.height.toLength()) }
      ?.let { drawGroove(it, rect, shape, scale, colors) }
  }
  drawPath(boardPath, colors.outline, style = Stroke(outlinePx))
}

/**
 * The groove darkens the wood under it (multiplied, so the grain still shows through), with a
 * shadowed outer wall and a lit inner one, as a routed cove looks under light from the viewer.
 */
private fun DrawScope.drawGroove(
  groove: JuiceGroove,
  rect: Rect,
  board: RoundRect,
  scale: Float,
  colors: BoardPreviewColors,
) {
  val width = groove.width.inches.toFloat() * scale
  val inset = groove.inset.inches.toFloat() * scale + width / 2f
  val centre =
    roundRect(rect.deflate(inset), board.topLeftCornerRadius.x - inset).coerceRadius(width)
  val radius = centre.topLeftCornerRadius.x
  fun edge(offset: Float) =
    Path().apply { addRoundRect(roundRect(rect.deflate(inset + offset), radius - offset)) }
  drawPath(
    Path().apply { addRoundRect(centre) },
    colors.groove,
    alpha = GROOVE_FILL_ALPHA,
    style = Stroke(width),
    blendMode = BlendMode.Multiply,
  )
  val line = Stroke(GROOVE_EDGE_WIDTH * density)
  drawPath(
    edge(-width / 2f),
    colors.groove,
    alpha = GROOVE_EDGE_ALPHA,
    style = line,
    blendMode = BlendMode.Multiply,
  )
  drawPath(edge(width / 2f), colors.highlight, alpha = GROOVE_LIGHT_ALPHA, style = line)
}

/**
 * A groove's centre line keeps at least half its width as radius, so its inner edge stays round.
 */
private fun RoundRect.coerceRadius(width: Float): RoundRect =
  roundRect(Rect(left, top, right, bottom), max(topLeftCornerRadius.x, width / 2f))

private fun Size.swapped(): Size = Size(height, width)

private fun DrawScope.drawPiece(
  p: PreparedPiece,
  transform: PreviewTransform,
  viewPpi: Float,
  cache: TextureCache,
) {
  val path = transform.path(p.polygon)
  val spec = p.spec
  if (spec == null) {
    drawPath(path, MISSING_WOOD)
    return
  }
  val placement = p.placement
  // Texture axes: the strip's x and y. On the board's own axes that is x along the long grain,
  // or along the slice (board y) for end grain.
  val texture = placement?.frame?.size ?: if (p.transposed) p.frame.size.swapped() else p.frame.size
  var ppi = viewPpi
  while (texture.maxDimension * ppi > MAX_TEXTURE_SIDE && ppi > MIN_TEXTURE_PPI) ppi /= 2f
  val w = ceil(texture.width * ppi).toInt().coerceAtLeast(1)
  val h = ceil(texture.height * ppi).toInt().coerceAtLeast(1)
  val key =
    TextureKey(
      p.piece.speciesId,
      p.piece.seedIndex,
      p.piece.laminationIndex,
      p.piece.fibre,
      p.finish,
      ppi,
    )
  val image = cache.get(key, spec.copy(pixelsPerInch = ppi), w, h)
  clipPath(path) {
    withTransform(
      {
        if (placement == null) {
          translate(transform.offset.x, transform.offset.y)
          scale(transform.scale, transform.scale, pivot = Offset.Zero)
          transform(p.imageToBoard(ppi).toMatrix())
        } else {
          translate(transform.offset.x, transform.offset.y)
          scale(transform.scale, transform.scale, pivot = Offset.Zero)
          transform(placement.toBoard.toMatrix())
          translate(placement.frame.left, placement.frame.top)
          scale(1f / ppi, 1f / ppi, pivot = Offset.Zero)
        }
      },
    ) {
      drawImage(
        image,
        dstSize = IntSize(image.width, image.height),
        filterQuality = FilterQuality.High,
      )
    }
  }
}
