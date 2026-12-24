package com.jaygindin.graincraft.app.ui.preview

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.jaygindin.graincraft.app.ui.editor.Finish
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.layout.BoardLayout
import com.jaygindin.graincraft.core.layout.Fibre
import com.jaygindin.graincraft.core.layout.Piece
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.texture.TextureSpec
import com.jaygindin.graincraft.core.texture.textureSeed
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.math.max
import kotlin.math.min

/**
 * Where a piece that is not axis-aligned takes its texture from: [frame] is the part of its strip
 * that its pieces cover, in the strip's coordinates (inches), and [toBoard] maps the strip onto the
 * board in inches. Texture x runs along the strip's x and texture y along its y.
 */
internal class StripPlacement(val frame: Rect, val toBoard: Affine2)

/**
 * A piece ready to draw, in board inches. [frame] is the rectangle its texture covers on the board:
 * for end grain, the same size for every cell of a strip (its largest cell on the board, since the
 * layout keeps only what survives the trim), so every slice of a strip shows the same rings, and a
 * cell trimmed more than the others shows part of the same frame.
 *
 * An axis-aligned piece is drawn from its frame under its own quarter turn or mirror (see
 * [imageToBoard]). Its strip's x is texture x, so a piece whose strip x runs across the board is
 * [transposed] (texture x is board y).
 *
 * Any other piece has a [placement] and is drawn from its strip's texture under its transform.
 */
internal class PreparedPiece(
  val piece: Piece,
  val polygon: List<Offset>,
  val frame: Rect,
  val spec: TextureSpec?,
  val transposed: Boolean,
  val finish: Finish,
  val placement: StripPlacement? = null,
) {
  fun contains(p: Offset): Boolean {
    var inside = false
    var j = polygon.lastIndex
    for (i in polygon.indices) {
      val a = polygon[i]
      val b = polygon[j]
      if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) {
        inside = !inside
      }
      j = i
    }
    return inside
  }
}

private data class StripKey(val speciesId: String, val seedIndex: Int, val lamination: Int)

private val Piece.stripKey: StripKey
  get() = StripKey(speciesId, seedIndex, laminationIndex)

/** True when the piece's strip x runs across the board, as an end-grain cell's does. */
private val Affine2.transposed: Boolean
  get() = a == 0.0

private fun Length.inchesF(): Float = inches.toFloat()

/** The transform with its offsets in inches instead of nanometres. */
private fun Affine2.inInches(): Affine2 {
  val nm = Length.NM_PER_INCH.toDouble()
  return copy(tx = tx / nm, ty = ty / nm)
}

/** The bounds of [piece]'s polygon in its strip's coordinates, in inches. */
private fun stripBounds(piece: Piece, toBoard: Affine2): Rect {
  val toStrip = toBoard.inverse()
  val points = piece.polygon.map { toStrip.apply(Vec2(it.x.inches, it.y.inches)) }
  return Rect(
    points.minOf { it.x }.toFloat(),
    points.minOf { it.y }.toFloat(),
    points.maxOf { it.x }.toFloat(),
    points.maxOf { it.y }.toFloat(),
  )
}

private fun Piece.bounds(): Rect {
  val xs = polygon.map { it.x.inchesF() }
  val ys = polygon.map { it.y.inchesF() }
  return Rect(xs.min(), ys.min(), xs.max(), ys.max())
}

/** Works out each piece's polygon, texture frame and texture spec once per layout and finish. */
internal fun prepareBoard(layout: BoardLayout, woods: Woods, finish: Finish): List<PreparedPiece> {
  val bounds = layout.pieces.map { it.bounds() }
  // The largest cell of each strip is its whole cross-section; trimmed cells are smaller. It is
  // kept in the strip's axes, so cells turned a quarter from each other share it.
  val sections = mutableMapOf<StripKey, Size>()
  // The part of each strip that its pieces cover, for pieces drawn under their transform.
  val stripFrames = mutableMapOf<StripKey, Rect>()
  layout.pieces.forEachIndexed { i, piece ->
    val key = piece.stripKey
    if (!piece.transform.axisAligned) {
      val b = stripBounds(piece, piece.transform.inInches())
      stripFrames[key] = stripFrames[key]?.union(b) ?: b
    } else if (piece.fibre == Fibre.Z) {
      val b = bounds[i].size.inStripAxes(piece.transform)
      val seen = sections[key] ?: Size.Zero
      sections[key] = Size(max(seen.width, b.width), max(seen.height, b.height))
    }
  }
  return layout.pieces.mapIndexed { i, piece ->
    val b = bounds[i]
    val t = piece.transform
    val placement =
      if (t.axisAligned) null
      else StripPlacement(stripFrames.getValue(piece.stripKey), t.inInches())
    val frame =
      if (placement == null && piece.fibre == Fibre.Z) {
        cellFrame(b, sections.getValue(piece.stripKey).inStripAxes(t))
      } else {
        b
      }
    PreparedPiece(
      piece = piece,
      polygon = piece.polygon.map { Offset(it.x.inchesF(), it.y.inchesF()) },
      frame = frame,
      spec = textureSpec(piece, woods, finish),
      transposed = placement == null && t.transposed,
      finish = finish,
      placement = placement,
    )
  }
}

/** A size on the board measured along its strip's axes, or back: transposing is its own inverse. */
private fun Size.inStripAxes(t: Affine2): Size = if (t.transposed) Size(height, width) else this

private fun Rect.union(other: Rect): Rect =
  Rect(
    min(left, other.left),
    min(top, other.top),
    max(right, other.right),
    max(bottom, other.bottom),
  )

/** An end-grain cell's frame: its strip's whole [section], placed over the cell's bounds [b]. */
private fun cellFrame(b: Rect, section: Size): Rect {
  // A cell trimmed by the board's near edge lost its near side, so its frame hangs off it.
  val left = if (b.left <= 0f && b.width < section.width) b.right - section.width else b.left
  val top = if (b.top <= 0f && b.height < section.height) b.bottom - section.height else b.top
  return Rect(Offset(left, top), section)
}

private fun textureSpec(piece: Piece, woods: Woods, finish: Finish): TextureSpec? =
  woods.byId(piece.speciesId)?.let {
    TextureSpec(
      tones = if (finish == Finish.OILED) it.oiled else it.raw,
      poreType = it.poreType,
      fibre = piece.fibre,
      seed = textureSeed(piece.speciesId, piece.seedIndex, piece.laminationIndex),
      pixelsPerInch = 0f,
      face = piece.face,
    )
  }

/**
 * The species, the strip and the slice a piece came from, for the hover tooltip. Strips are
 * numbered by their place in panel 1; mortar is just mortar.
 */
internal fun Piece.label(woods: Woods): String {
  val name = woods.byId(speciesId)?.name ?: speciesId
  val source = if (role == StripRole.MORTAR) "mortar" else "strip ${seedIndex + 1}"
  return listOfNotNull(name, source, sliceIndex?.let { "slice ${it + 1}" }).joinToString(" · ")
}
