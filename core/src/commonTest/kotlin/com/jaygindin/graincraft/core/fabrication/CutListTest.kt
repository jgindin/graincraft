package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.patterns.build
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals

class CutListTest {
  private val profile = ShopProfile()

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun faceGrainParts(thickness: Length, widths: List<Length>): List<CutPart> {
    val pattern = PatternSpec.Stripes(widths.map { Strip("hard-maple", it) })
    val target = Dimensions(inch(16), widths.reduce { a, b -> a + b }, thickness)
    return cutListOf(build(GrainMode.FACE_GRAIN, target, pattern, profile).recipe, profile)
  }

  @Test
  fun faceGrainStripsLieFlat() {
    val parts = faceGrainParts(inch(0, 3, 4), listOf(inch(3), inch(5), inch(0, 1, 4), inch(3)))
    val wide = parts.single { it.width == inch(5) }
    assertEquals(inch(0, 13, 16), wide.height)
    assertEquals(Nominal.FOUR_QUARTER, wide.stock)
    assertEquals(inch(0, 13, 16), wide.fromThickness)
    assertEquals(inch(5), wide.ripWidth)
    val narrow = parts.single { it.width == inch(0, 1, 4) }
    assertEquals(Nominal.FOUR_QUARTER, narrow.stock)
    assertEquals(inch(0, 13, 16), narrow.fromThickness)
    assertEquals(inch(0, 1, 4), narrow.ripWidth)
  }

  @Test
  fun faceGrainStripLiesFlatEvenWhereOnEdgeIsCheaper() {
    // 3/4" by 1-9/16": on edge from 4/4 would cost less than flat from 8/4.
    val parts = faceGrainParts(inch(1, 1, 2), listOf(inch(3), inch(0, 3, 4), inch(3)))
    val strip = parts.single { it.width == inch(0, 3, 4) }
    assertEquals(Nominal.EIGHT_QUARTER, strip.stock)
    assertEquals(inch(1, 9, 16), strip.fromThickness)
    assertEquals(inch(0, 3, 4), strip.ripWidth)
  }
}
