package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import com.jaygindin.graincraft.app.ui.editor.Finish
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
 * lamination), its fibre, the finish, the bucketed density, and whether the image is [mirrored],
 * flipped left to right.
 */
data class TextureKey(
  val speciesId: String,
  val seedIndex: Int,
  val laminationIndex: Int,
  val fibre: Fibre,
  val finish: Finish,
  val pixelsPerInch: Float,
  val mirrored: Boolean,
)

/**
 * Rendered grain textures, keyed by strip and size, keeping the [maxEntries] most recently used.
 * The spec a texture was rendered from is kept with it, so a wood whose colours were edited since
 * is rendered again rather than shown stale.
 */
class TextureCache(private val images: ArgbImageFactory, private val maxEntries: Int = 256) {
  private data class Key(val texture: TextureKey, val width: Int, val height: Int)

  private class Entry(val spec: TextureSpec, val image: ImageBitmap)

  // A LinkedHashMap keeps insertion order, so re-inserting on every hit keeps it in LRU order.
  private val entries = LinkedHashMap<Key, Entry>()

  fun get(texture: TextureKey, spec: TextureSpec, widthPx: Int, heightPx: Int): ImageBitmap {
    val key = Key(texture, widthPx, heightPx)
    val hit = entries.remove(key)?.takeIf { it.spec == spec }
    if (hit != null) {
      entries[key] = hit
      return hit.image
    }
    val pixels = GrainTexture.render(spec, widthPx, heightPx)
    if (texture.mirrored) mirror(pixels, widthPx)
    val image = images.create(pixels, widthPx, heightPx)
    entries[key] = Entry(spec, image)
    while (entries.size > maxEntries) entries.remove(entries.keys.first())
    return image
  }
}

/** Flips row-major pixels left to right in place. */
private fun mirror(pixels: IntArray, width: Int) {
  for (row in pixels.indices step width) {
    var a = row
    var b = row + width - 1
    while (a < b) {
      val t = pixels[a]
      pixels[a++] = pixels[b]
      pixels[b--] = t
    }
  }
}
