package com.jaygindin.graincraft.core.layout

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.HalfPlane
import com.jaygindin.graincraft.core.geometry.Polygon
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Part
import com.jaygindin.graincraft.core.recipe.RecipeEngine
import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.roundToLong

/**
 * Lays out the finished board's face from the board assembly of a recipe run, [finished] being the
 * size the recipe reached.
 *
 * An end-grain face shows each part's shape as it lies, fibres up. An edge-grain top is the board
 * seen from above its cross-section: each part reaching the top runs the whole length, across the
 * board where it lies across the cross-section, fibres along. A face-grain top is read the same
 * way, and each piece also carries where the face lies in its strip. Pieces are clipped to the face
 * and snapped to nanometres; one too small to see is dropped. Pieces are listed along the length,
 * then across: by their nearest corner to the board's start, then to its near side.
 */
fun layoutOf(run: RecipeRun, finished: Dimensions): BoardLayout =
  BoardLayout(
    finished,
    LayoutReader(run, finished)
      .pieces()
      .sortedWith(compareBy({ p -> p.polygon.minOf { it.x } }, { p -> p.polygon.minOf { it.y } })),
  )

/**
 * Rounds a plane coordinate to the nanometre. Every vertex goes through this one function, so a
 * vertex two pieces share lands on the same nanometre in both and the pieces still tile.
 */
internal fun snap(nanometres: Double): Length = Length(nanometres.roundToLong())

/** A piece under a square micron is a sliver left by rounding, not wood anyone can see. */
private const val MIN_AREA = RecipeEngine.TOLERANCE_NM * RecipeEngine.TOLERANCE_NM

private class LayoutReader(private val run: RecipeRun, private val finished: Dimensions) {
  private val length = finished.length.nanometres.toDouble()
  private val width = finished.width.nanometres.toDouble()
  private val panels = panelNames(run)

  fun pieces(): List<Piece> {
    val board = run.assemblies.getValue(run.recipe.board)
    return when (run.recipe.view) {
      View.END_GRAIN_FACE ->
        board.parts.mapNotNull { part -> piece(part, part.shape, Fibre.Z, part.fromStrip) }
      View.EDGE_GRAIN_TOP,
      View.FACE_GRAIN_TOP -> {
        val top = finished.thickness.nanometres - RecipeEngine.TOLERANCE_NM
        val faceGrain = run.recipe.view == View.FACE_GRAIN_TOP
        board.parts
          .filter { it.shape.bounds().y1 >= top }
          .mapNotNull { part ->
            val across = part.shape.bounds()
            val f = part.fromStrip
            // The strip's length runs along the board and its profile's x across it.
            val toBoard = Affine2(1.0, 0.0, 0.0, f.a, 0.0, f.tx)
            val face = Polygon.rect(0.0, across.x0, length, across.x1)
            piece(part, face, Fibre.X, toBoard, if (faceGrain) faceFrame(part) else null)
          }
      }
    }
  }

  /**
   * Where the board's top edge lies in the part's strip, through the inverse of `fromStrip`; a
   * resawn part's show face is drawn where it was sawn (see [Part.sawnAt]). A face-grain builder
   * gives every strip a heart side, so one without is a bug.
   */
  private fun faceFrame(part: Part): FaceFrame {
    val top = finished.thickness.nanometres.toDouble()
    val across = part.shape.bounds()
    val depth =
      part.sawnAt ?: part.fromStrip.inverse().apply(Vec2((across.x0 + across.x1) / 2, top)).y
    val strip = part.strip.profile.bounds()
    val heartUp =
      requireNotNull(part.strip.heartUp) { "face-grain strip ${part.strip.id} has no heart side" }
    return FaceFrame(
      depth = depth,
      stripWidth = strip.x1 - strip.x0,
      stripHeight = strip.y1 - strip.y0,
      heartUp = heartUp,
    )
  }

  private fun piece(
    part: Part,
    shape: Polygon,
    fibre: Fibre,
    transform: Affine2,
    face: FaceFrame? = null,
  ): Piece? {
    val polygon = shape.clipToFace()?.let(::snapped) ?: return null
    val strip = part.strip
    return Piece(
      polygon = polygon,
      speciesId = strip.speciesId,
      fibre = fibre,
      sourceStrip = strip.id,
      seedIndex = strip.seedIndex,
      laminationIndex = strip.laminationIndex,
      sliceIndex = part.sliceIndex,
      role = strip.role,
      woodRole = strip.woodRole,
      transform = transform,
      panelName = panels[strip.id] ?: run.recipe.board,
      face = face,
    )
  }

  private fun Polygon.clipToFace(): Polygon? =
    clip(HalfPlane(Vec2(1.0, 0.0), length))
      ?.clip(HalfPlane(Vec2(-1.0, 0.0), 0.0))
      ?.clip(HalfPlane(Vec2(0.0, 1.0), width))
      ?.clip(HalfPlane(Vec2(0.0, -1.0), 0.0))
}

/**
 * The snapped polygon, counter-clockwise from its lowest, leftmost corner, so equal pieces have
 * equal point lists; null when snapping leaves less than [MIN_AREA].
 */
private fun snapped(shape: Polygon): List<Point>? {
  val points = ArrayList<Point>(shape.points.size)
  for (v in shape.points) {
    val p = Point(snap(v.x), snap(v.y))
    if (points.lastOrNull() != p) points += p
  }
  while (points.size > 1 && points.first() == points.last()) points.removeAt(points.lastIndex)
  if (points.size < MIN_POINTS || area(points) < MIN_AREA) return null
  val start = points.indices.minWith(compareBy({ points[it].y }, { points[it].x }))
  return points.drop(start) + points.take(start)
}

private const val MIN_POINTS = 3

/** The shoelace area, taken about the first point so board-sized coordinates keep precision. */
private fun area(points: List<Point>): Double {
  val o = points.first()
  var sum = 0.0
  for (i in 1 until points.lastIndex) {
    val p = points[i]
    val q = points[i + 1]
    val px = (p.x - o.x).nanometres.toDouble()
    val py = (p.y - o.y).nanometres.toDouble()
    val qx = (q.x - o.x).nanometres.toDouble()
    val qy = (q.y - o.y).nanometres.toDouble()
    sum += px * qy - qx * py
  }
  return sum / 2
}

/**
 * The long-grain panel each strip was glued into: the sub-panel when the panel was split. A later
 * glue-up of whole panels, such as split edge-grain boards joined, keeps the sub-panel names.
 */
private fun panelNames(run: RecipeRun): Map<Int, String> {
  val names = HashMap<Int, String>()
  fun partsOf(name: String) = run.assemblies[name]?.parts.orEmpty()
  for (step in run.recipe.steps) {
    if (step is Step.Glue && step.rule == ArrangeRule.PANEL) {
      for (part in partsOf(step.into)) names.getOrPut(part.strip.id) { step.into }
    } else if (step is Step.Split) {
      for (name in step.names) for (part in partsOf(name)) names[part.strip.id] = name
    }
  }
  return names
}
