package com.jaygindin.graincraft.core.geometry

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PolygonTest {
  private val unit = Polygon.rect(0.0, 0.0, 1e6, 1e6)

  @Test
  fun rectAreaAndBounds() {
    val r = Polygon.rect(1.0, 2.0, 4.0, 6.0)
    assertEquals(12.0, r.area(), 1e-9)
    assertEquals(Rect2(1.0, 2.0, 4.0, 6.0), r.bounds())
  }

  @Test
  fun clipRectByDiagonal() {
    val clipped = assertNotNull(unit.clip(HalfPlane(Vec2(1.0, 1.0), 1e6)))
    assertEquals(5e11, clipped.area(), 1.0)
  }

  @Test
  fun clipKeepingEverythingKeepsTheArea() {
    val clipped = assertNotNull(unit.clip(HalfPlane(Vec2(1.0, 0.0), 2e6)))
    assertEquals(1e12, clipped.area(), 1.0)
  }

  @Test
  fun clipAwayEverything() {
    assertNull(unit.clip(HalfPlane(Vec2(1.0, 0.0), -1e6)))
  }

  @Test
  fun clipTouchingOnlyAnEdgeLeavesNothing() {
    assertNull(unit.clip(HalfPlane(Vec2(1.0, 0.0), 0.0)))
  }

  @Test
  fun clipNeverExtrapolatesPastTheEdgeNearTheBoundary() {
    // The first right-hand vertex is within the tolerance of the line and the next is just beyond
    // it, so the crossing must not be computed from their tiny difference.
    val p =
      Polygon(
        listOf(Vec2(0.0, 0.0), Vec2(5.0 + 0.5e-6, 0.0), Vec2(5.0 + 1.5e-6, 1.0), Vec2(0.0, 1.0)),
      )
    val clipped = assertNotNull(p.clip(HalfPlane(Vec2(1.0, 0.0), 5.0)))
    val input = p.bounds()
    for (v in clipped.points) {
      assertTrue(v.x in input.x0..input.x1 && v.y in input.y0..input.y1, "$v outside $input")
    }
  }

  @Test
  fun intersectionAreaOfOffsetSquares() {
    val a = Polygon.rect(0.0, 0.0, 2e6, 2e6)
    val b = Polygon.rect(1e6, 1e6, 3e6, 3e6)
    assertEquals(1e12, a.intersectionArea(b), 1.0)
    assertEquals(1e12, b.intersectionArea(a), 1.0)
  }

  @Test
  fun disjointPolygonsHaveNoIntersection() {
    val a = Polygon.rect(0.0, 0.0, 1.0, 1.0)
    val b = Polygon.rect(5.0, 5.0, 6.0, 6.0)
    assertEquals(0.0, a.intersectionArea(b), 0.0)
  }

  @Test
  fun parallelogramArea() {
    val a = 25_400_000.0
    val s = sin(PI / 3)
    val c = cos(PI / 3)
    val p =
      Polygon(listOf(Vec2(0.0, 0.0), Vec2(a, 0.0), Vec2(a + a * c, a * s), Vec2(a * c, a * s)))
    assertEquals(a * a * sqrt(3.0) / 2, p.area(), 1.0)
  }

  @Test
  fun transformedKeepsCounterClockwiseOrder() {
    val p = Polygon.rect(0.0, 0.0, 2.0, 1.0).transformed(Affine2.mirrorY())
    assertEquals(Rect2(0.0, -1.0, 2.0, 0.0), p.bounds())
    val q = Polygon.rect(0.0, 0.0, 2.0, 1.0).transformed(Affine2.translate(1.0, 1.0))
    assertEquals(Rect2(1.0, 1.0, 3.0, 2.0), q.bounds())
  }

  @Test
  fun minWidthIsTheNarrowestAcross() {
    assertEquals(3.0, Polygon.rect(0.0, 0.0, 3.0, 5.0).minWidth(), 1e-9)
    assertEquals(3.0, Polygon.rect(0.0, 0.0, 5.0, 3.0).minWidth(), 1e-9)
    // A 3-4-5 right triangle is narrowest across its hypotenuse: 12/5, not at its tips.
    val triangle = Polygon(listOf(Vec2(0.0, 0.0), Vec2(4.0, 0.0), Vec2(0.0, 3.0)))
    assertEquals(2.4, triangle.minWidth(), 1e-9)
    // Turning a shape does not change how wide it is.
    val turned = Polygon.rect(0.0, 0.0, 3.0, 5.0).transformed(Affine2.rotate(PI / 5))
    assertEquals(3.0, turned.minWidth(), 1e-9)
  }
}
