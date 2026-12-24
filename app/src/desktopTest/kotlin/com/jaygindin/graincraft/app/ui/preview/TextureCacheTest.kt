package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import com.jaygindin.graincraft.app.platform.SkiaArgbImageFactory
import com.jaygindin.graincraft.app.ui.editor.Finish
import com.jaygindin.graincraft.core.layout.FaceFrame
import com.jaygindin.graincraft.core.layout.Fibre
import com.jaygindin.graincraft.core.texture.GrainTexture
import com.jaygindin.graincraft.core.texture.TextureSpec
import com.jaygindin.graincraft.core.wood.WoodCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class TextureCacheTest {
  private class CountingFactory : ArgbImageFactory {
    var created = 0

    override fun create(argb: IntArray, width: Int, height: Int): ImageBitmap {
      created++
      return SkiaArgbImageFactory.create(argb, width, height)
    }
  }

  private val walnut = WoodCatalog.byId("black-walnut")!!

  private fun spec(seed: Int = 1, ppi: Float = 32f) =
    TextureSpec(walnut.raw, walnut.poreType, Fibre.Z, seed, pixelsPerInch = ppi)

  /** The key for a strip of walnut whose seed index is the spec's seed. */
  private fun key(spec: TextureSpec) =
    TextureKey(
      "black-walnut",
      spec.seed,
      0,
      spec.fibre,
      Finish.RAW,
      spec.pixelsPerInch,
    )

  @Test
  fun theSameSpecAndSizeReturnTheSameBitmap() {
    val factory = CountingFactory()
    val cache = TextureCache(factory)
    val first = cache.get(key(spec()), spec(), 48, 48)
    val second = cache.get(key(spec()), spec(), 48, 48)
    assertSame(first, second)
    assertEquals(1, factory.created)
    assertNotSame(first, cache.get(key(spec()), spec(), 64, 48))
    assertNotSame(first, cache.get(key(spec(seed = 2)), spec(seed = 2), 48, 48))
    assertEquals(3, factory.created)
  }

  @Test
  fun aWoodWhoseColoursChangedIsRenderedAgain() {
    val factory = CountingFactory()
    val cache = TextureCache(factory)
    val first = cache.get(key(spec()), spec(), 8, 8)
    val recoloured = spec().copy(tones = walnut.oiled)
    assertNotSame(first, cache.get(key(spec()), recoloured, 8, 8))
    assertEquals(2, factory.created)
  }

  @Test
  fun theBitmapHoldsTheTexturePixels() {
    val cache = TextureCache(SkiaArgbImageFactory)
    val image = cache.get(key(spec()), spec(), 20, 10)
    val expected = GrainTexture.render(spec(), 20, 10)
    val pixels = image.toPixelMap()
    assertEquals(20, image.width)
    assertEquals(10, image.height)
    for (y in 0 until 10) {
      for (x in 0 until 20) assertEquals(expected[y * 20 + x], pixels[x, y].toArgb(), "$x,$y")
    }
  }

  @Test
  fun evictsTheLeastRecentlyUsedPastMaxPixels() {
    val factory = CountingFactory()
    // Room for two 8 × 8 textures.
    val cache = TextureCache(factory, maxPixels = 2 * 64)
    val a = cache.get(key(spec(seed = 1)), spec(seed = 1), 8, 8)
    cache.get(key(spec(seed = 2)), spec(seed = 2), 8, 8)
    // Using `a` again makes seed 2 the least recently used, so seed 3 pushes it out.
    assertSame(a, cache.get(key(spec(seed = 1)), spec(seed = 1), 8, 8))
    cache.get(key(spec(seed = 3)), spec(seed = 3), 8, 8)
    assertEquals(3, factory.created)
    assertSame(a, cache.get(key(spec(seed = 1)), spec(seed = 1), 8, 8))
    assertEquals(3, factory.created)
    cache.get(key(spec(seed = 2)), spec(seed = 2), 8, 8)
    assertEquals(4, factory.created)
  }

  @Test
  fun aTextureRenderedAgainTakesOnlyItsOwnRoom() {
    val factory = CountingFactory()
    val cache = TextureCache(factory, maxPixels = 2 * 64)
    cache.get(key(spec()), spec(), 8, 8)
    val recoloured = spec().copy(tones = walnut.oiled)
    val again = cache.get(key(spec()), recoloured, 8, 8)
    // The recoloured texture replaced the first, so a second one still fits beside it.
    cache.get(key(spec(seed = 2)), spec(seed = 2), 8, 8)
    assertSame(again, cache.get(key(spec()), recoloured, 8, 8))
    assertEquals(3, factory.created)
  }

  /**
   * A bookmatch's two halves come from one strip but show faces at different depths, so each keeps
   * its own texture rather than pushing the other out on every redraw.
   */
  @Test
  fun faceFrameIsPartOfTheKey() {
    val factory = CountingFactory()
    val cache = TextureCache(factory)
    val face = FaceFrame(25_400_000.0, 139_700_000.0, 44_450_000.0, heartUp = true)
    val opened = face.copy(depth = face.depth - 4_762_500.0)
    val flat = spec().copy(fibre = Fibre.X)
    fun get(f: FaceFrame) = cache.get(key(flat).copy(face = f), flat.copy(face = f), 16, 8)
    val first = get(face)
    val second = get(opened)
    assertNotSame(first, second)
    assertSame(first, get(face))
    assertSame(second, get(opened))
    assertNotSame(first, get(face.copy(heartUp = false)))
    assertEquals(3, factory.created)
  }

  @Test
  fun pixelDensityIsBucketedToAPowerOfTwoBetween16And256() {
    assertEquals(16f, bucketPixelsPerInch(1f))
    assertEquals(16f, bucketPixelsPerInch(16f))
    assertEquals(32f, bucketPixelsPerInch(16.5f))
    assertEquals(64f, bucketPixelsPerInch(50f))
    assertEquals(64f, bucketPixelsPerInch(64f))
    assertEquals(256f, bucketPixelsPerInch(200f))
    assertEquals(256f, bucketPixelsPerInch(5000f))
  }
}
