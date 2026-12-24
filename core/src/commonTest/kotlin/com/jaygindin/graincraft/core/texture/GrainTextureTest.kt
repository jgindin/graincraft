package com.jaygindin.graincraft.core.texture

import com.jaygindin.graincraft.core.layout.FaceFrame
import com.jaygindin.graincraft.core.layout.Fibre
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.WoodCatalog
import com.jaygindin.graincraft.core.wood.WoodSpecies
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GrainTextureTest {
  private fun species(id: String): WoodSpecies = WoodCatalog.byId(id)!!

  private fun spec(
    id: String = "black-walnut",
    fibre: Fibre = Fibre.Z,
    seed: Int = textureSeed(id, 0, 0),
  ): TextureSpec {
    val wood = species(id)
    return TextureSpec(wood.raw, wood.poreType, fibre, seed, 32f)
  }

  private fun channel(argb: Int, shift: Int): Int = (argb shr shift) and 0xFF

  private fun distance(a: Int, b: Int): Double {
    var sum = 0.0
    for (shift in intArrayOf(16, 8, 0)) {
      val d = (channel(a, shift) - channel(b, shift)).toDouble()
      sum += d * d
    }
    return sum
  }

  private fun meanColour(pixels: IntArray): Int {
    var r = 0L
    var g = 0L
    var b = 0L
    for (p in pixels) {
      r += channel(p, 16)
      g += channel(p, 8)
      b += channel(p, 0)
    }
    val n = pixels.size
    return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
  }

  private fun grey(argb: Int): Int = channel(argb, 16) * 3 + channel(argb, 8) * 6 + channel(argb, 0)

  private fun meanDiffs(pixels: IntArray, size: Int): Pair<Double, Double> {
    var across = 0.0
    var along = 0.0
    var count = 0
    for (y in 0 until size - 1) {
      for (x in 0 until size - 1) {
        val here = grey(pixels[y * size + x])
        across += abs(here - grey(pixels[y * size + x + 1]))
        along += abs(here - grey(pixels[(y + 1) * size + x]))
        count++
      }
    }
    return across / count to along / count
  }

  @Test
  fun deterministic() {
    val a = GrainTexture.render(spec(), 64, 48)
    val b = GrainTexture.render(spec(), 64, 48)
    assertEquals(64 * 48, a.size)
    assertContentEquals(a, b)
    assertTrue(a.all { (it ushr 24) == 0xFF })
  }

  @Test
  fun longGrainVariesAcrossNotAlong() {
    val (horizontal, vertical) = meanDiffs(GrainTexture.render(spec(fibre = Fibre.X), 64, 64), 64)
    assertTrue(horizontal < vertical / 2, "horizontal $horizontal vertical $vertical")
  }

  @Test
  fun endGrainVariesBothWays() {
    for (id in listOf("black-walnut", "hard-maple", "white-oak")) {
      for (strip in 0 until 6) {
        val (h, v) =
          meanDiffs(GrainTexture.render(spec(id, seed = textureSeed(id, strip, 0)), 64, 64), 64)
        assertTrue(h < v * 3 && v < h * 3, "$id strip $strip horizontal $h vertical $v")
      }
    }
  }

  @Test
  fun usesTheSpeciesTones() {
    val ids = listOf("black-walnut", "hard-maple", "african-padauk")
    for (fibre in Fibre.entries) {
      for (id in ids) {
        val mean = meanColour(GrainTexture.render(spec(id, fibre), 64, 64))
        val own = distance(mean, species(id).raw.base.argb)
        for (other in ids.filter { it != id }) {
          assertTrue(own < distance(mean, species(other).raw.base.argb), "$id $fibre vs $other")
        }
      }
    }
  }

  private fun luminanceDeviation(pixels: IntArray): Double {
    val lum = pixels.map {
      0.299 * channel(it, 16) + 0.587 * channel(it, 8) + 0.114 * channel(it, 0)
    }
    val mean = lum.average()
    return kotlin.math.sqrt(lum.sumOf { (it - mean) * (it - mean) } / lum.size)
  }

  /**
   * A 1-1/2" cell at 64 pixels per inch, about how a whole board fills a window, must show its
   * rings plainly: raw and oiled, for a dark, a pale and a mid-toned wood, on several strips.
   */
  @Test
  fun endGrainRingsShowAtAWholeBoardView() {
    for (id in listOf("black-walnut", "hard-maple", "american-cherry")) {
      val wood = species(id)
      for (tones in listOf(wood.raw, wood.oiled)) {
        for (strip in 0 until 4) {
          val spec = TextureSpec(tones, wood.poreType, Fibre.Z, textureSeed(id, strip, 0), 64f)
          val sd = luminanceDeviation(GrainTexture.render(spec, 96, 96))
          assertTrue(sd >= 12.0, "$id strip $strip luminance deviation $sd")
        }
      }
    }
  }

  @Test
  fun differentStripsDiffer() {
    val a = GrainTexture.render(spec(seed = textureSeed("black-walnut", 0, 0)), 64, 64)
    val b = GrainTexture.render(spec(seed = textureSeed("black-walnut", 1, 0)), 64, 64)
    assertFalse(a.contentEquals(b))
  }

  @Test
  fun seedIsStableAndSensitive() {
    assertEquals(textureSeed("hard-maple", 2, 3), textureSeed("hard-maple", 2, 3))
    val seeds =
      setOf(
        textureSeed("hard-maple", 2, 3),
        textureSeed("hard-maple", 3, 2),
        textureSeed("black-walnut", 2, 3),
        textureSeed("hard-maple", 2, 4),
      )
    assertEquals(4, seeds.size)
  }

  /** FNV-1a over the pixels, so a pinned value is the same on every platform. */
  private fun fingerprint(pixels: IntArray): Int {
    var h = -2128831035
    for (p in pixels) h = (h xor p) * 16777619
    return h
  }

  @Test
  fun edgeGrainUnchangedWithoutFace() {
    val seed = textureSeed("white-oak", 2, 1)
    val long = fingerprint(GrainTexture.render(spec("white-oak", Fibre.X, seed), 96, 40))
    val end = fingerprint(GrainTexture.render(spec("white-oak", Fibre.Z, seed), 48, 40))
    assertEquals(-1376400930 to 1196188379, long to end)
  }

  private fun nm(inches: Double) = inches * Length.NM_PER_INCH

  /** A face like example G's maple: 5" by 13/16" as milled, its top 25/32" up from the heart. */
  private val maple = FaceFrame(nm(25.0 / 32), nm(5.0), nm(13.0 / 16), heartUp = false)

  private fun faceSpec(face: FaceFrame, seed: Int = textureSeed("hard-maple", 1, 0)): TextureSpec {
    val wood = species("hard-maple")
    return TextureSpec(wood.raw, wood.poreType, Fibre.X, seed, 32f, face)
  }

  @Test
  fun faceTextureDependsOnDepthAndHeart() {
    val base = GrainTexture.render(faceSpec(maple), 160, 96)
    assertContentEquals(base, GrainTexture.render(faceSpec(maple), 160, 96))
    val deeper = maple.copy(depth = maple.depth - nm(1.0 / 16))
    assertFalse(base.contentEquals(GrainTexture.render(faceSpec(deeper), 160, 96)))
    val heartUp = maple.copy(heartUp = true)
    assertFalse(base.contentEquals(GrainTexture.render(faceSpec(heartUp), 160, 96)))
    val edgeGrain = GrainTexture.render(faceSpec(maple).copy(face = null), 160, 96)
    assertFalse(base.contentEquals(edgeGrain))
  }

  private fun meanAbsoluteDifference(a: IntArray, b: IntArray): Double {
    var sum = 0L
    for (i in a.indices) {
      for (shift in intArrayOf(16, 8, 0)) sum += abs(channel(a[i], shift) - channel(b[i], shift))
    }
    return sum.toDouble() / (a.size * 3)
  }

  /**
   * Across a narrow strip the figure hardly curves, so its rings would cross the strip as darker
   * blocks that read as butt joints: a strip under 1/2" shows the straight lines of edge grain.
   */
  @Test
  fun narrowFaceStripsReadAsStraightLongGrain() {
    fun face(width: Double) = FaceFrame(nm(25.0 / 32), nm(width), nm(13.0 / 16), heartUp = true)
    for (index in 0 until 8) {
      val seed = textureSeed("hard-maple", index, 0)
      for (width in listOf(1.0 / 4, 7.0 / 16)) {
        val strip = faceSpec(face(width), seed)
        val h = (width * 32).toInt()
        assertContentEquals(
          GrainTexture.render(strip.copy(face = null), 512, h),
          GrainTexture.render(strip, 512, h),
          "$width wide, strip $index",
        )
      }
      val half = faceSpec(face(1.0 / 2), seed)
      assertFalse(
        GrainTexture.render(half.copy(face = null), 512, 16)
          .contentEquals(GrainTexture.render(half, 512, 16)),
        "a 1/2\" strip, $index, shows its figure",
      )
    }
  }

  /** Each row's mean colour: the grain lines and the figure's place across, whatever its phase. */
  private fun rowMeans(pixels: IntArray, width: Int): IntArray =
    IntArray(pixels.size / width) { meanColour(pixels.copyOfRange(it * width, (it + 1) * width)) }

  /**
   * A bookmatch's halves show faces 3/16" apart in depth in one strip. The board draws the second
   * mirrored over the seam (the piece's transform does that, not the texture), so the halves are
   * compared here as rendered, in the strip's own frame: both show the same grain lines and the
   * same arches across, much more so than another board does. The depth moves each ring a little
   * along the length (at about 6 to 10 rings an inch, 3/16" is a ring or two), so pixel by pixel
   * the halves match no better than any two boards; across the strip, averaged along the length,
   * they do.
   */
  @Test
  fun bookmatchHalvesNearlyMirror() {
    val w = 512
    val h = 176
    val face = FaceFrame(nm(1.0), nm(5.5), nm(1.75), heartUp = true)
    val opened = face.copy(depth = face.depth - nm(3.0 / 16))
    for (strip in 0 until 4) {
      val seed = textureSeed("black-walnut", strip, 0)
      val other = textureSeed("black-walnut", strip + 4, 0)
      fun render(f: FaceFrame, s: Int) =
        GrainTexture.render(spec(fibre = Fibre.X, seed = s).copy(face = f), w, h)
      val near = rowMeans(render(face, seed), w)
      val far = rowMeans(render(opened, seed), w)
      val halves = meanAbsoluteDifference(near, far)
      val boards = meanAbsoluteDifference(near, rowMeans(render(face, other), w))
      assertTrue(halves < boards * 2 / 3, "strip $strip halves $halves boards $boards")
      // Both halves cut the same rings about the same pith, each ring at most 3/16" of radius away.
      val nearFigure = CathedralFigure(face, seed, 5.5)
      val farFigure = CathedralFigure(opened, seed, 5.5)
      assertEquals(nearFigure.pithAcross, farFigure.pithAcross)
      for (along in listOf(0.0, 8.0, 16.0)) {
        for (across in listOf(0.0, 2.75, 5.5)) {
          val shift = abs(nearFigure.ring(across, along) - farFigure.ring(across, along))
          val most = 3.0 / 16 * nearFigure.ringsPerInch + 1e-9
          assertTrue(shift <= most, "strip $strip shift $shift")
        }
      }
    }
  }

  /** How far the ring number moves along a line across the strip at [along], [from] to [to]. */
  private fun ringSpread(figure: CathedralFigure, along: Double, from: Double, to: Double): Double {
    val rings = (0..100).map { figure.ring(from + (to - from) * it / 100, along) }
    return rings.max() - rings.min()
  }

  /**
   * Straight over the pith the face meets each ring at a shallow angle, so the rings spread into
   * the cathedral's arches; at the strip's edge they bunch into near-straight lines. (Along the
   * length every line crosses rings at the same rate, the log's taper, so the arches show across.)
   */
  @Test
  fun cathedralArchesOverThePith() {
    val across = 5.0
    for (strip in 0 until 8) {
      for (face in listOf(maple, maple.copy(heartUp = true))) {
        val figure = CathedralFigure(face, textureSeed("hard-maple", strip, 0), across)
        val pith = figure.pithAcross
        assertTrue(pith in 0.0..across, "strip $strip pith $pith")
        val edge = if (pith < across / 2) across - 1 else 0.0
        for (along in listOf(2.0, 8.0, 14.0)) {
          val over = ringSpread(figure, along, pith - 0.5, pith + 0.5)
          val atEdge = ringSpread(figure, along, edge, edge + 1)
          assertTrue(over * 4 < atEdge, "strip $strip at $along: over the pith $over, edge $atEdge")
          assertTrue(atEdge > 1, "strip $strip at $along: edge $atEdge rings in an inch")
        }
      }
    }
  }
}
