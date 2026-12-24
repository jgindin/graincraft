package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import com.jaygindin.graincraft.app.ui.editor.Finish
import com.jaygindin.graincraft.core.layout.FaceFrame
import com.jaygindin.graincraft.core.layout.Fibre
import com.jaygindin.graincraft.core.texture.GrainTexture
import com.jaygindin.graincraft.core.texture.TextureSpec

/**
 * Turns ARGB pixels (row-major, as [GrainTexture] makes them) into an [ImageBitmap]. Common Compose
 * has no fast way to do this, so each platform supplies one.
 */
fun interface ArgbImageFactory {
  fun create(argb: IntArray, width: Int, height: Int): ImageBitmap
}

/** The platform's [ArgbImageFactory], provided by the app shell. */
val LocalArgbImageFactory: ProvidableCompositionLocal<ArgbImageFactory> = staticCompositionLocalOf {
  error("No ArgbImageFactory is provided")
}

private const val MIN_PPI = 16
private const val MAX_PPI = 256

/**
 * The texture density for a view drawn at [pixelsPerInch]: the next power of two, from 16 to 256,
 * so zooming re-renders a texture only when the density doubles or halves.
 */
fun bucketPixelsPerInch(pixelsPerInch: Float): Float {
  var bucket = MIN_PPI
  while (bucket < pixelsPerInch && bucket < MAX_PPI) bucket *= 2
  return bucket.toFloat()
}

/**
 * Which texture a strip needs: the strip (its species, its seed index and which board of a
 * lamination), its fibre, the finish and the bucketed density. A turned piece is drawn from the
 * same image under its turn, so every piece of a strip shares it. A face-grain piece's [face] is
 * part of it too: a bookmatch's halves come from one strip but show faces at their own depths.
 */
data class TextureKey(
  val speciesId: String,
  val seedIndex: Int,
  val laminationIndex: Int,
  val fibre: Fibre,
  val finish: Finish,
  val pixelsPerInch: Float,
  val face: FaceFrame? = null,
)

/**
 * The pixels the texture cache keeps, about 128 MB: a whole board at the density it is fitted at,
 * however many textures it has. A painted grid gives every strip of every panel its own texture,
 * over ten thousand on a large grid, so a count of images would evict a board's textures while it
 * draws them and render them all again on every redraw.
 */
const val TEXTURE_CACHE_PIXELS = 1L shl 25

/**
 * Rendered grain textures, keyed by strip and size, keeping the most recently used ones up to
 * [maxPixels] pixels in all (and always the newest). The spec a texture was rendered from is kept
 * with it, so a wood whose colours were edited since is rendered again rather than shown stale.
 */
class TextureCache(
  private val images: ArgbImageFactory,
  private val maxPixels: Long = TEXTURE_CACHE_PIXELS,
) {
  private data class Key(val texture: TextureKey, val width: Int, val height: Int) {
    val pixels: Long
      get() = width.toLong() * height
  }

  private class Entry(val spec: TextureSpec, val image: ImageBitmap)

  // A LinkedHashMap keeps insertion order, so re-inserting on every hit keeps it in LRU order.
  private val entries = LinkedHashMap<Key, Entry>()
  private var pixels = 0L

  fun get(texture: TextureKey, spec: TextureSpec, widthPx: Int, heightPx: Int): ImageBitmap {
    val key = Key(texture, widthPx, heightPx)
    val held = entries.remove(key)
    if (held != null && held.spec == spec) {
      entries[key] = held
      return held.image
    }
    if (held != null) pixels -= key.pixels
    val rendered = GrainTexture.render(spec, widthPx, heightPx)
    val image = images.create(rendered, widthPx, heightPx)
    entries[key] = Entry(spec, image)
    pixels += key.pixels
    while (pixels > maxPixels && entries.size > 1) {
      val oldest = entries.keys.first()
      entries.remove(oldest)
      pixels -= oldest.pixels
    }
    return image
  }
}
