package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CUBE_EDGE
import com.jaygindin.graincraft.core.fabrication.validate
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Polygon
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.BevelRip
import com.jaygindin.graincraft.core.recipe.Placement
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.LongGrainFlattening
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.shop.longGrainFlattening
import com.jaygindin.graincraft.core.shop.splitLimit
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.units.max
import kotlin.math.ceil
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** Both bevels are at 30° from square: the rhombi's sides lie at 30° to the band. */
internal const val CUBE_BEVEL_DEGREES = 30.0

private val SQRT_3 = sqrt(3.0)

/** cos 30°, which turns a kerf square to the blade into its width along a blank's face. */
private val COS_30 = SQRT_3 / 2

/** A band is three half edges tall: a cube's side face and half its top. */
private const val HALF_EDGES_PER_BAND = 3

/**
 * What is left of a parallelogram blank against the fence after its last cut, on the face against
 * the table. The strips come off the far side of a blade tilted away from the fence, so without it
 * the last cut would need the blade to meet the table at the fence; an inch rides the fence and
 * takes a push stick, and no shop setting already gives this size.
 */
internal val FENCE_REMNANT = Length.inches(1)

/** Each period holds a left and a right parallelogram, a down triangle and an up triangle. */
private const val PIECES_PER_PERIOD = 4

/** One wood each for the cubes' tops, left sides and right sides, lightest to darkest. */
internal val CUBE_ROLES =
  listOf(
    WoodRole("Top", RoleKind.LIGHTEST),
    WoodRole("Left", RoleKind.MIDDLE),
    WoodRole("Right", RoleKind.DARKEST),
  )

private const val TOP = 0
private const val LEFT = 1
private const val RIGHT = 2

/**
 * Stacked cubes of three woods, in one generation of glue-up. A band of long-grain pieces runs
 * across the board, a period `P = a·√3` (one cube's width) repeated: a left and a right
 * parallelogram, bevel-ripped from blanks of the side woods, standing on top-wood triangles, with a
 * top-wood triangle in the V between their tops. The band is flattened to the row height and
 * crosscut into slices, and the slices are glued along the board with every other row shifted half
 * a period, so each row's down triangles meet the next row's up triangles and make the cubes' tops.
 *
 * The length is exact: the rows share it. The width is trimmed from the middle of what every row
 * covers, past the ragged ends of the bands.
 */
class TumblingCubesBuilder(private val pattern: PatternSpec.TumblingCubes) : PatternBuilder {
  override fun build(
    mode: GrainMode,
    target: Dimensions,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): BuildOutcome {
    validate(mode, target, pattern)?.let {
      return BuildOutcome.Failed(it)
    }
    val fit = CubesFit(pattern, target, profile)
    return CubesWriter(pattern, fit, target, profile)
      .write()
      .toOutcome(target, emptyList(), CUBE_ROLES)
  }
}

/**
 * Tumbling cubes' sizes, from the design's "Tumbling cubes" formulas. Every shop number is a
 * [Length]; each one that comes from the angle is worked out in `Double` and rounded to the
 * nanometre once, here.
 */
internal class CubesFit(
  pattern: PatternSpec.TumblingCubes,
  target: Dimensions,
  profile: ShopProfile,
) {
  /**
   * N: rows `1.5·a` long, as near the target edge as keeps the fitted edge within its bounds, so no
   * board needs a bevel blank thicker than 8/4 or a band deeper than a common saw cuts.
   */
  val rows: Int =
    roundedCount(target.length, pattern.targetEdge * HALF_EDGES_PER_BAND / 2)
      .coerceIn(
        countAtLeast(target.length, CUBE_EDGE.endInclusive * HALF_EDGES_PER_BAND / 2),
        countAtMost(target.length, CUBE_EDGE.start * HALF_EDGES_PER_BAND / 2),
      )

  /** The rows share the length exactly; they differ by at most a nanometre. */
  val rowHeights: List<Length> = splitEvenly(target.length, rows)

  /** h: the band's height once flattened, the first (largest) row's. */
  val bandHeight: Length = rowHeights.first()

  /** a = 2h/3: the cube's edge. */
  val edge: Length = bandHeight * 2 / HALF_EDGES_PER_BAND

  /** P = a·√3: one cube's width, the band's period. */
  val period: Length = Length((edge.nm * SQRT_3).roundToLong())

  /** How far every other row moves across: half a period. */
  val shift: Length = period / 2

  /** n: periods enough that every row covers `W + 2e` once every other row is shifted. */
  val periods: Int =
    ceil(((target.width + profile.edgeTrimPerSide * 2).nm + period.nm / 2) / period.nm).toInt()

  /** What flattens the band, chosen for its overall width `(n + 1)·P`. */
  val flattening: LongGrainFlattening = longGrainFlattening(period * (periods + 1), profile)

  /** The parallelogram blanks' thickness, `a·sin 60°`. */
  val blankThickness: Length = Length((edge.nm * COS_30).roundToLong())

  /** A kerf measured along a blank's face, square to the tilted blade: `k / cos 30°`. */
  private val kerfAlong = profile.kerf.nm / COS_30

  /** The fence moves `a + k / cos 30°` for each parallelogram. */
  val fenceAdvance: Length = Length((edge.nm + kerfAlong).roundToLong())

  /**
   * A parallelogram blank: `n` strips, `n + 1` cuts, the `a/2` the first cut takes off the far
   * end's table face (`a·sin 60°·tan 30°`), and the remnant left against the fence, `n·a + (n +
   * 1)·k / cos 30° + a/2 + r` wide.
   */
  val blankWidth: Length =
    Length(
      (periods * edge.nm + (periods + 1) * kerfAlong + edge.nm / 2 + FENCE_REMNANT.nm)
        .roundToLong(),
    )

  /** A triangle blank's thickness: the triangle's height `a/2` on half the flatten allowance. */
  val triangleThickness: Length = (edge + flattening.allowance) / 2

  /** The width every row covers, `(n − ½)·P`. */
  val coveredWidth: Length = Length(((periods - 0.5) * period.nm).roundToLong())
}

/** The fewest `element`s that cover `length`. */
private fun countAtLeast(length: Length, element: Length): Int =
  ((length.nanometres + element.nanometres - 1) / element.nanometres).toInt()

/** The most `element`s that fit in `length`, and at least one. */
private fun countAtMost(length: Length, element: Length): Int =
  maxOf(1, (length.nanometres / element.nanometres).toInt())

/**
 * Writes the band, its flattening and slices, and the rows. The band is in its own coordinates, x
 * across and y up, from 0 to `h + Δp`. With `d = Δp/2`, the up triangles' bases lie on y = 0 and
 * they stand on a band `d` deep; the parallelograms run from y = d, their upright sides `a` long;
 * the down triangles' bases lie on y = `h + Δp`. The extra up triangle comes first, then period `j`
 * from 1 to `n`: the left parallelogram from `jP − P/2` to `jP`, the right one from `jP` to `jP +
 * P/2`, the down triangle between their tops, and the up triangle from `jP` to `(j + 1)P`.
 */
private class CubesWriter(
  private val pattern: PatternSpec.TumblingCubes,
  private val fit: CubesFit,
  private val actual: Dimensions,
  private val profile: ShopProfile,
) {
  private val writer = RecipeWriter()
  private val flattening = fit.flattening
  private val allowance = profile.finalFlattenAllowance()
  private val sliceThickness = actual.thickness + allowance
  private val length =
    max((sliceThickness + profile.kerf) * fit.rows + profile.endTrim, profile.minPanelLength)

  private val a = fit.edge.nm
  private val p = fit.period.nm
  private val half = p / 2
  private val d = flattening.allowance.nm / 2

  fun write(): Written {
    val limit = splitLimit(flattening, endGrainPanel = true, profile)
    // The first period also holds the extra up triangle, half a period wider at the band's end;
    // every sub-panel is half a period wider than its periods where its zigzag edge overhangs.
    val widths = List(fit.periods) { if (it == 0) fit.period + fit.shift else fit.period }
    val groups = splitPanel(widths, limit, edge = fit.shift) ?: return noValidSplit(limit)
    val names = subPanelNames(PANEL_1, groups.size)
    glueBand(groups, names)
    for (name in names) {
      writer.add(Step.FlattenLongGrain(name, fit.bandHeight, flattening.allowance, flattening))
    }
    for (name in names) {
      val slices = List(fit.rows) { "$name/$it" }
      writer.add(
        Step.Crosscut(name, fit.rows, sliceThickness, profile.kerf, slices, fit.bandHeight),
      )
    }
    glueRows(names)
    return recipeWithinLimits(writer.recipe(BOARD, View.END_GRAIN_FACE), profile)
  }

  /**
   * The faces' blanks are milled first, so the cut list starts with them, then the triangles; each
   * piece's seed is its place in the band, so no two pieces share a texture.
   */
  private fun glueBand(groups: List<IntRange>, names: List<String>) {
    val panelOf = groups.flatMapIndexed { g, range -> List(range.count()) { names[g] } }
    val n = fit.periods
    // Period j's pieces lie at 4j − 3 to 4j in the band, after the extra up triangle at 0.
    fun at(j: Int) = j * PIECES_PER_PERIOD
    val lefts =
      (1..n).map { j -> blankStrip(pattern.left, LEFT, left(), at(j) - 3, panelOf[j - 1]) }
    val rights =
      (1..n).map { j -> blankStrip(pattern.right, RIGHT, right(), at(j) - 2, panelOf[j - 1]) }
    val ups = (0..n).map { k -> triangle(seed = at(k), panelOf[maxOf(k, 1) - 1]) }
    val downs = (1..n).map { j -> triangle(seed = at(j) - 1, panelOf[j - 1]) }
    val placements =
      listOf(place(ups[0], Affine2.translate(0.0, 0.0))) +
        (1..n).flatMap { j ->
          listOf(
            place(lefts[j - 1], Affine2.translate(j * p - half, d)),
            place(rights[j - 1], Affine2.translate(j * p, d)),
            // A down triangle is an up one turned end for end, its base on the band's top.
            place(downs[j - 1], Affine2(-1.0, 0.0, 0.0, -1.0, j * p + half, 2 * d + a * 3 / 2)),
            place(ups[j], Affine2.translate(j * p, 0.0)),
          )
        }
    writer.add(Step.Glue(PANEL_1, placements, ArrangeRule.PANEL))
    if (groups.size > 1) {
      val parts = groups.map { r ->
        val first = if (r.first == 0) 0 else r.first * PIECES_PER_PERIOD + 1
        (first..(r.last + 1) * PIECES_PER_PERIOD).toList()
      }
      writer.add(Step.Split(PANEL_1, parts, names))
    }
  }

  private fun place(m: Milled, t: Affine2) = Placement("s${m.strip.id}", t)

  private fun blankStrip(species: String, role: Int, profile: Polygon, seed: Int, panel: String) =
    writer.millBevelled(
      StripSpec(species, StripRole.PLAIN, role, seed),
      fit.blankWidth,
      MillTarget(panel, fit.blankThickness, length),
      BevelCut(profile, BevelRip(CUBE_BEVEL_DEGREES, fit.fenceAdvance, false), fit.periods),
    )

  /**
   * One triangle per blank `P` wide, stood on edge for both bevels; the blade rises only to the
   * middle of the blank's width, `P/2`.
   */
  private fun triangle(seed: Int, panel: String): Milled {
    val profile =
      Polygon(
        listOf(Vec2(0.0, 0.0), Vec2(p, 0.0), Vec2(p, d), Vec2(half, d + a / 2), Vec2(0.0, d)),
      )
    val bevel = BevelRip(CUBE_BEVEL_DEGREES, flattening.allowance / 2, true, depth = fit.shift)
    return writer.millBevelled(
      StripSpec(pattern.top, StripRole.PLAIN, TOP, seed),
      fit.period,
      MillTarget(panel, fit.triangleThickness, length),
      BevelCut(profile, bevel, perBlank = 1),
    )
  }

  /**
   * Its upright sides at x = 0 (from a/2 up) and x = P/2 (from 0 up), sloping down to the right.
   */
  private fun left() =
    Polygon(listOf(Vec2(0.0, a / 2), Vec2(half, 0.0), Vec2(half, a), Vec2(0.0, a * 3 / 2)))

  /** Its upright sides at x = 0 (from 0 up) and x = P/2 (from a/2 up), sloping up to the right. */
  private fun right() =
    Polygon(listOf(Vec2(0.0, 0.0), Vec2(half, a / 2), Vec2(half, a * 3 / 2), Vec2(0.0, a)))

  /**
   * Each row is a slice of every sub-panel, which keep the band's coordinates: band (x, y) goes to
   * board (y + rowStart, x + across). The unshifted rows cover `[P/2, (n + ½)·P]` of the band and
   * the shifted ones `[P, (n + 1)·P]`, so the board is centred on `[P, (n + ½)·P]`.
   */
  private fun glueRows(names: List<String>) {
    val across = actual.width / 2 - fit.period * (2 * fit.periods + HALF_EDGES_PER_BAND) / 2 / 2
    var x = Length.ZERO
    val placements =
      fit.rowHeights.flatMapIndexed { i, height ->
        val y = if (i % 2 == 1) across + fit.shift else across
        val t = Affine2(0.0, 1.0, 1.0, 0.0, x.nm, y.nm)
        x += height
        names.map { Placement("$it/$i", t) }
      }
    writer.add(Step.Glue(BOARD, placements, ArrangeRule.BANDS_SHIFTED_HALF))
    writer.add(Step.FlattenEndGrain(BOARD, profile.endGrainFlattening, allowance))
    writer.add(Step.Trim(BOARD, Rect2(0.0, 0.0, actual.length.nm, actual.width.nm), ends = false))
  }
}
