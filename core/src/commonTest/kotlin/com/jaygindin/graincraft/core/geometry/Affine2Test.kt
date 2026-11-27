package com.jaygindin.graincraft.core.geometry

import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Affine2Test {
  @Test
  fun rotateQuarterTurnsIsExact() {
    val r = Affine2.rotateQuarterTurns(1)
    assertEquals(Vec2(0.0, 1.0), r.apply(Vec2(1.0, 0.0)))
    assertTrue(r.axisAligned)
  }

  @Test
  fun quarterTurnsWrapAndHandleNegatives() {
    assertEquals(Vec2(-1.0, 0.0), Affine2.rotateQuarterTurns(2).apply(Vec2(1.0, 0.0)))
    assertEquals(Vec2(0.0, -1.0), Affine2.rotateQuarterTurns(-1).apply(Vec2(1.0, 0.0)))
    assertEquals(Vec2(1.0, 0.0), Affine2.rotateQuarterTurns(4).apply(Vec2(1.0, 0.0)))
  }

  @Test
  fun arbitraryRotationIsNotAxisAligned() {
    assertFalse(Affine2.rotate(PI / 6).axisAligned)
    assertTrue(Affine2.IDENTITY.axisAligned)
    assertTrue(Affine2.swapXY().axisAligned)
  }

  @Test
  fun composeAndInverse() {
    val t = Affine2.translate(3e6, -2e6) * Affine2.rotate(PI / 6) * Affine2.mirrorY()
    val p = Vec2(1.5e6, 7.25e6)
    val back = (t * t.inverse()).apply(p)
    assertEquals(p.x, back.x, 1e-6)
    assertEquals(p.y, back.y, 1e-6)
    val back2 = t.inverse().apply(t.apply(p))
    assertEquals(p.x, back2.x, 1e-6)
    assertEquals(p.y, back2.y, 1e-6)
  }

  @Test
  fun timesAppliesTheRightOperandFirst() {
    val moveThenFlip = Affine2.mirrorY() * Affine2.translate(0.0, 5.0)
    assertEquals(Vec2(2.0, -5.0), moveThenFlip.apply(Vec2(2.0, 0.0)))
  }

  @Test
  fun timesKeepsTheLeftTranslationAndMovesTheRightOne() {
    val t = Affine2.translate(10.0, 20.0) * Affine2.rotateQuarterTurns(1)
    assertEquals(Vec2(10.0, 21.0), t.apply(Vec2(1.0, 0.0)))
    val u = Affine2.rotateQuarterTurns(1) * Affine2.translate(10.0, 20.0)
    assertEquals(Vec2(-20.0, 10.0), u.apply(Vec2(0.0, 0.0)))
  }

  @Test
  fun mirrorFlipsOrientation() {
    assertTrue(Affine2.mirrorY().mirrored)
    assertTrue(Affine2.swapXY().mirrored)
    assertFalse(Affine2.rotate(1.0).mirrored)
    val flipped = Polygon.rect(0.0, 0.0, 2.0, 1.0).transformed(Affine2.mirrorY())
    assertEquals(2.0, flipped.area(), 1e-12)
  }
}
