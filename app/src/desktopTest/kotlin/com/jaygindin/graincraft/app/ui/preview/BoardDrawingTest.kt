package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.ui.geometry.Offset
import com.jaygindin.graincraft.app.ui.editor.Finish
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.layout.BoardLayout
import com.jaygindin.graincraft.core.layout.FaceFrame
import com.jaygindin.graincraft.core.layout.Fibre
import com.jaygindin.graincraft.core.layout.Piece
import com.jaygindin.graincraft.core.layout.Point
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.WoodCatalog
import kotlin.math.PI
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BoardDrawingTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val c = PreviewExamples.compile(PreviewExamples.c)

  private fun near(expected: Float, actual: Float) =
    assertEquals(expected, actual, absoluteTolerance = 1e-4f)

  @Test
  fun everyCellOfAStripSharesOneTextureFrameAndSeed() {
    val prepared = prepareBoard(a.layout, PreviewExamples.woods, Finish.RAW)
    val strip1 = prepared.filter { it.piece.seedIndex == 0 }
    assertEquals(12, strip1.size)
    for (p in strip1) {
      near(1.5f, p.frame.width)
      near(1.5f, p.frame.height)
      assertEquals(strip1.first().spec!!.seed, p.spec!!.seed)
      assertTrue(p.transposed)
    }
    // Upright rows put strip 1 at the near edge and turned rows at the far edge.
    val (turned, upright) = strip1.partition { it.piece.sliceIndex!! % 2 == 1 }
    assertEquals(6, turned.size)
    upright.forEach { near(0f, it.frame.top) }
    turned.forEach { near(10.5f, it.frame.top) }
  }

  @Test
  fun aBrickTrimmedMoreThanItsNeighboursShowsPartOfTheSameFrame() {
    val prepared = prepareBoard(c.layout, PreviewExamples.woods, Finish.OILED)
    val bricks = prepared.filter { it.piece.speciesId == "american-cherry" }
    val cherry = WoodCatalog.byId("american-cherry")!!
    bricks.forEach { assertEquals(cherry.oiled, it.spec!!.tones) }
    for ((_, strip) in bricks.groupBy { it.piece.seedIndex }) {
      strip.forEach {
        near(strip.first().frame.width, it.frame.width)
        near(strip.first().frame.height, it.frame.height)
      }
    }
    // Shifted rows trim the edge strip by different amounts; the more-trimmed brick's frame hangs
    // off the board, so its inner side lines up with the others'.
    val hanging = bricks.filter { it.frame.top < 0f }
    assertTrue(hanging.isNotEmpty())
    hanging.forEach { p -> near(p.polygon.maxOf { it.y }, p.frame.bottom) }
  }

  @Test
  fun longGrainIsNotTransposed() {
    val b = PreviewExamples.compile(PreviewExamples.b)
    val prepared = prepareBoard(b.layout, PreviewExamples.woods, Finish.RAW)
    assertTrue(prepared.none { it.transposed })
    prepared.forEach { near(16f, it.frame.width) }
  }

  /** A face-grain piece's texture knows where its face lies in its strip; edge grain's doesn't. */
  @Test
  fun aFaceGrainPieceCarriesItsFaceIntoItsTexture() {
    val b = PreviewExamples.compile(PreviewExamples.b)
    val face = FaceFrame(19_843_750.0, 127_000_000.0, 20_637_500.0, heartUp = true)
    val pieces = b.layout.pieces.mapIndexed { i, p -> if (i == 0) p.copy(face = face) else p }
    val prepared =
      prepareBoard(BoardLayout(b.layout.size, pieces), PreviewExamples.woods, Finish.RAW)
    assertEquals(face, prepared.first().spec!!.face)
    assertTrue(prepared.drop(1).all { it.spec!!.face == null })
  }

  /** Examples A, B and C are drawn from frames, and only their end grain is transposed. */
  @Test
  fun axisAlignedPiecesAreDrawnFromFramesAndEndGrainIsTransposed() {
    val b = PreviewExamples.compile(PreviewExamples.b)
    for (compiled in listOf(a, b, c)) {
      val prepared = prepareBoard(compiled.layout, PreviewExamples.woods, Finish.RAW)
      for (p in prepared) {
        assertNull(p.placement, "piece ${p.piece}")
        assertEquals(p.piece.fibre == Fibre.Z, p.transposed)
      }
    }
  }

  @Test
  fun rotatedPieceUsesTransformPath() {
    val inch = Length.inches(1)
    val square = listOf(Vec2(0.0, 0.0), Vec2(1.0, 0.0), Vec2(1.0, 1.0), Vec2(0.0, 1.0))
    fun piece(transform: Affine2): Piece {
      val points = square.map {
        val q = transform.apply(Vec2(it.x * inch.nanometres, it.y * inch.nanometres))
        Point(Length(q.x.roundToLong()), Length(q.y.roundToLong()))
      }
      return c.layout.pieces.first().copy(polygon = points, transform = transform)
    }
    val turned = Affine2.translate(2.0 * inch.nanometres, 0.0) * Affine2.rotate(PI / 6)
    val layout =
      BoardLayout(
        c.layout.size,
        listOf(piece(Affine2.swapXY()), piece(turned)),
      )
    val (upright, rotated) = prepareBoard(layout, PreviewExamples.woods, Finish.RAW)
    assertNull(upright.placement)
    val placement = assertNotNull(rotated.placement)
    // The strip's texture covers the piece's own square in the strip's coordinates.
    near(0f, placement.frame.left)
    near(0f, placement.frame.top)
    near(1f, placement.frame.width)
    near(1f, placement.frame.height)
    near(2f, placement.toBoard.tx.toFloat())
  }

  @Test
  fun aTransformBecomesTheSameDrawingMatrix() {
    val t = Affine2.translate(3.0, -2.0) * Affine2.rotate(PI / 6)
    val m = t.toMatrix()
    for (v in listOf(Vec2(0.0, 0.0), Vec2(1.0, 0.0), Vec2(0.5, 2.0))) {
      val expected = t.apply(v)
      val actual = m.map(Offset(v.x.toFloat(), v.y.toFloat()))
      near(expected.x.toFloat(), actual.x)
      near(expected.y.toFloat(), actual.y)
    }
  }

  @Test
  fun theTooltipNamesTheStripAsPhaseOneDid() {
    val first = a.layout.pieces.first()
    assertEquals("Black Walnut · strip 1 · slice 1", first.label(PreviewExamples.woods))
    val brick = c.layout.pieces.first { it.role == StripRole.BRICK && it.seedIndex == 2 }
    assertEquals("American Cherry · strip 3 · slice 1", brick.label(PreviewExamples.woods))
    val b = PreviewExamples.compile(PreviewExamples.b)
    assertEquals("Hard Maple · strip 2", b.layout.pieces[1].label(PreviewExamples.woods))
  }

  @Test
  fun theTooltipSaysMortarForEveryMortarPiece() {
    val mortar = c.layout.pieces.filter { it.role == StripRole.MORTAR }
    assertTrue(mortar.any { it.seedIndex >= 0 } && mortar.any { it.seedIndex < 0 })
    for (p in mortar) assertTrue(" · mortar" in p.label(PreviewExamples.woods), "piece $p")
  }

  @Test
  fun theTooltipLabelNamesMortarRows() {
    val mortar = c.layout.pieces.first { it.seedIndex < 0 }
    assertEquals("Hard Maple · mortar · slice 1", mortar.label(PreviewExamples.woods))
  }
}
