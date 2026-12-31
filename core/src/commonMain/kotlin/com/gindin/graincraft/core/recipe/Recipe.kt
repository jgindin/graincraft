package com.gindin.graincraft.core.recipe

import com.gindin.graincraft.core.design.FlatteningMethod
import com.gindin.graincraft.core.geometry.Affine2
import com.gindin.graincraft.core.geometry.Polygon
import com.gindin.graincraft.core.geometry.Rect2
import com.gindin.graincraft.core.geometry.Vec2
import com.gindin.graincraft.core.shop.LongGrainFlattening
import com.gindin.graincraft.core.units.Length
import kotlinx.serialization.Serializable

enum class StripRole {
  PLAIN,
  BRICK,
  MORTAR,
}

/**
 * One milled strip. `profile` is in the strip's own coordinates; `seedIndex` feeds textureSeed. A
 * face-grain strip has a heart side, the side that faced the tree's pith: `heartUp` is true when it
 * is toward +y in the strip's coordinates. It is null for strips of other grains.
 */
data class SourceStrip(
  val id: Int,
  val speciesId: String,
  val profile: Polygon,
  val role: StripRole,
  val woodRole: Int,
  val seedIndex: Int,
  val laminationIndex: Int = 0,
  val heartUp: Boolean? = null,
)

/**
 * `fromStrip` maps strip coordinates to this assembly's coordinates. `sawnAt` is set on a part cut
 * by a resaw: the strip's `y` at the middle of the kerf. Both halves of a resawn board show their
 * sawn faces, and the face is drawn there for both, so the halves draw as an exact mirror.
 */
data class Part(
  val strip: SourceStrip,
  val shape: Polygon,
  val fromStrip: Affine2,
  val sliceIndex: Int? = null,
  val sawnAt: Double? = null,
)

/** A named set of parts in the plane across the fibres, with its length along them. */
data class Assembly(val name: String, val parts: List<Part>, val length: Length)

data class Placement(val assembly: String, val transform: Affine2)

/** How a glue-up lays out its assemblies; the build guide reads it, the engine does not. */
enum class ArrangeRule {
  PANEL,
  SAME_WAY,
  ALTERNATE_ROTATED,
  ALTERNATE_SHIFTED_WITH_MORTAR,
  STICKS_ALTERNATE_TURNED,
  ROWS_SHIFTED_BY_CELL,
  STAIRCASE,
  COLUMNS_MIRRORED_AND_SLID,
  PAINTED_ROWS,
  RANDOM_FLIPS_AND_SHIFTS,
  BANDS_SHIFTED_HALF,
  BOOK_OPENED,
}

/**
 * A blank bevel-ripped with the blade `tiltDegrees` from square, the fence moved `fenceAdvance` for
 * each cut (or, for a blank stood on edge, set that far from the blade at the table). The blade
 * rises through the stock's thickness, its width when it stands on edge, unless the cut stops
 * `depth` up.
 */
@Serializable
data class BevelRip(
  val tiltDegrees: Double,
  val fenceAdvance: Length,
  val stockOnEdge: Boolean,
  val depth: Length? = null,
)

/**
 * Counted milled parts; the cut list reads these. A bevelled part is a blank ripped into strips.
 */
data class MilledPart(
  val speciesId: String,
  val count: Int,
  val width: Length,
  val height: Length,
  val length: Length,
  val strips: List<SourceStrip>,
  val panelNames: List<String>,
  val laminated: Boolean = false,
  val bevel: BevelRip? = null,
)

/**
 * One shop operation. Each carries the numbers the woodworker sets; the engine applies the ones
 * that change the plane or the length, and the rest (depths, tools, rules) are for the guide.
 */
sealed interface Step {
  /** Each strip becomes an assembly named "s<id>". */
  data class Mill(val parts: List<MilledPart>) : Step

  data class Glue(
    val into: String,
    val placements: List<Placement>,
    val rule: ArrangeRule,
    val slides: List<Length> = emptyList(),
  ) : Step

  /** `groups` are indices into the panel's parts, one group per name. */
  data class Split(val panel: String, val groups: List<List<Int>>, val names: List<String>) : Step

  /** Clips the panel to [allowance/2, allowance/2 + to] in y, then shifts it down to 0. */
  data class FlattenLongGrain(
    val panel: String,
    val to: Length,
    val allowance: Length,
    val tool: LongGrainFlattening,
  ) : Step

  /** `names.size == count`. */
  data class Crosscut(
    val from: String,
    val count: Int,
    val thickness: Length,
    val kerf: Length,
    val names: List<String>,
    val depth: Length,
  ) : Step

  /** `names.size == lines.size + 1`. */
  data class RipAssembly(
    val from: String,
    val lines: List<RipLine>,
    val kerf: Length,
    val names: List<String>,
    val depth: Length,
  ) : Step

  data class FlattenEndGrain(
    val assembly: String,
    val method: FlatteningMethod,
    val allowance: Length,
    val bothFaces: Boolean = false,
  ) : Step

  /**
   * Saws an assembly through its thickness at the middle, on a bandsaw with the assembly on edge,
   * taking out `kerf` and then planing `cleanup` off each sawn face. `names` are the top half, then
   * the bottom half; both keep their blank's coordinates, so the top half's sawn face is its
   * bottom.
   */
  data class Resaw(
    val from: String,
    val names: List<String>,
    val kerf: Length,
    val cleanup: Length,
  ) : Step {
    /** Each half's thickness off the saw from a `blank` this thick: the fence's distance too. */
    fun sawnHalf(blank: Length): Length = (blank - kerf) / 2
  }

  /** Clips to `keep` and moves its corner to the origin. */
  data class Trim(val assembly: String, val keep: Rect2, val ends: Boolean) : Step
}

/** A cut along `point + t·direction`; pieces are named in order of increasing offset. */
data class RipLine(val point: Vec2, val direction: Vec2)

/**
 * What the finished board's face is. Both long-grain tops are the top edge of the cross-section
 * stretched along the length; a face-grain top shows the strips' wide faces, lying flat.
 */
enum class View {
  END_GRAIN_FACE,
  EDGE_GRAIN_TOP,
  FACE_GRAIN_TOP,
}

data class Recipe(val steps: List<Step>, val board: String, val view: View)

data class RecipeRun(val recipe: Recipe, val assemblies: Map<String, Assembly>)
