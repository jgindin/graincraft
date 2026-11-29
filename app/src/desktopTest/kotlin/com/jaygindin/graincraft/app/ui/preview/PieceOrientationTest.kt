package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.ui.geometry.Rect
import com.jaygindin.graincraft.app.ui.editor.Finish
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.layout.BoardLayout
import com.jaygindin.graincraft.core.layout.Fibre
import com.jaygindin.graincraft.core.layout.Piece
import com.jaygindin.graincraft.core.layout.Point
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How an axis-aligned piece's texture is laid on the board, for each way the piece can lie. */
class PieceOrientationTest {
  private val a = PreviewExamples.compile(PreviewExamples.a)
  private val c = PreviewExamples.compile(PreviewExamples.c)

  private fun near(expected: Float, actual: Float, message: String? = null) =
    assertEquals(expected, actual, absoluteTolerance = 1e-4f, message = message)

  /** A's turned rows are half turns, so their cells' rings are turned, not mirrored. */
  @Test
  fun aTurnedRowOfAIsDrawnHalfTurned() {
    val prepared = prepareBoard(a.layout, PreviewExamples.woods, Finish.RAW)
    val turned = prepared.filter { it.piece.sliceIndex!! % 2 == 1 }
    assertEquals(48, turned.size)
    for (p in turned) {
      val toBoard = p.imageToBoard(16f)
      // An upright row's cell is transposed (strip x down the board, strip y along it); a half
      // turn runs both axes backwards, from the frame's far corner.
      val origin = toBoard.apply(Vec2(0.0, 0.0))
      near(p.frame.right, origin.x.toFloat())
      near(p.frame.bottom, origin.y.toFloat())
      assertTrue(toBoard.b < 0.0 && toBoard.c < 0.0, "piece ${p.piece}")
    }
  }

  /** A piece cut from [strip] (a rectangle in its strip's coordinates, in inches). */
  private fun pieceOf(strip: Rect, transform: Affine2, fibre: Fibre): Piece {
    val nm = Length.NM_PER_INCH.toDouble()
    val corners =
      listOf(
        Vec2(strip.left * nm, strip.top * nm),
        Vec2(strip.right * nm, strip.top * nm),
        Vec2(strip.right * nm, strip.bottom * nm),
        Vec2(strip.left * nm, strip.bottom * nm),
      )
    val points = corners.map {
      val q = transform.apply(it)
      Point(Length(q.x.roundToLong()), Length(q.y.roundToLong()))
    }
    return c.layout.pieces.first().copy(polygon = points, transform = transform, fibre = fibre)
  }

  /**
   * Every quarter turn, mirrored or not, lays the strip's texture on the board exactly as the piece
   * lies: the image pixel at (u, v) shows the strip's point `near corner + (u, v) / ppi`, so it
   * must land where the piece's transform takes that point. Phase 1 reversed only the strip's x,
   * which is right for just four of the eight.
   */
  @Test
  fun everyQuarterTurnAndMirrorDrawsTheStripExactly() {
    val nm = Length.NM_PER_INCH.toDouble()
    val strip = Rect(1f, 0.5f, 3f, 1.5f)
    val ppi = 4f
    for (fibre in Fibre.entries) {
      for (turns in 0..3) {
        for (mirror in listOf(false, true)) {
          val turn = Affine2.rotateQuarterTurns(turns)
          val linear = if (mirror) turn * Affine2.mirrorY() else turn
          val transform = Affine2.translate(6 * nm, 6 * nm) * linear
          val layout = BoardLayout(c.layout.size, listOf(pieceOf(strip, transform, fibre)))
          val prepared = prepareBoard(layout, PreviewExamples.woods, Finish.RAW).single()
          val toBoard = prepared.imageToBoard(ppi)
          for ((u, v) in listOf(0 to 0, 8 to 0, 0 to 4, 8 to 4, 3 to 1, 5 to 2)) {
            val stripPoint = Vec2((strip.left + u / ppi) * nm, (strip.top + v / ppi) * nm)
            val expected = transform.apply(stripPoint)
            val actual = toBoard.apply(Vec2(u.toDouble(), v.toDouble()))
            val where = "$fibre, $turns turns, mirror $mirror, pixel ($u, $v)"
            near((expected.x / nm).toFloat(), actual.x.toFloat(), where)
            near((expected.y / nm).toFloat(), actual.y.toFloat(), where)
          }
        }
      }
    }
  }

  /**
   * End-grain cells of one strip share a frame however they are turned: a quarter-turned cell and
   * an upright one trimmed by the board's edge both cover the strip's whole section.
   */
  @Test
  fun quarterTurnedEndGrainCellsShareTheStripsFrame() {
    val nm = Length.NM_PER_INCH.toDouble()
    val turned =
      pieceOf(
        Rect(0f, 0f, 2f, 1f),
        Affine2.translate(4 * nm, 1 * nm) * Affine2.rotateQuarterTurns(1),
        Fibre.Z,
      )
    // Upright, with its first half inch trimmed off by the board's near edge.
    val trimmed = pieceOf(Rect(0.5f, 0f, 2f, 1f), Affine2.translate(-0.5 * nm, 0.0), Fibre.Z)
    val layout = BoardLayout(c.layout.size, listOf(turned, trimmed))
    val (a, b) = prepareBoard(layout, PreviewExamples.woods, Finish.RAW)
    near(1f, a.frame.width)
    near(2f, a.frame.height)
    near(2f, b.frame.width)
    near(1f, b.frame.height)
    near(-0.5f, b.frame.left)
  }
}
