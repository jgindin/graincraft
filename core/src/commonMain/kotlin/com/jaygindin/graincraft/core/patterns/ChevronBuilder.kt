package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.fabrication.validate
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Placement
import com.jaygindin.graincraft.core.recipe.RipLine
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.shop.longGrainFlattening
import com.jaygindin.graincraft.core.shop.splitLimit
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.units.max
import com.jaygindin.graincraft.core.units.sum
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToLong
import kotlin.math.tan

/** At 45° tan α is 1, so the row height is a whole number of stripe periods, exactly. */
private const val EXACT_DEGREES = 45
private const val HALF_TURN_DEGREES = 180.0

/** Rows at least this deep, so the slices are stiff enough to glue up as a staircase. */
private val MIN_ROW = Length.inches(1)

/**
 * Columns of diagonal stripes along the board, every other column turned over so the stripes meet
 * in V's. It takes two generations of glue-up:
 * 1. panel 1 is the stripe period repeated across its width, flattened to the row height and
 *    crosscut into slices; the slices are glued as a staircase, each row shifted across by whole
 *    stripe periods so the stripes run straight on, which sets them at the angle to the staircase;
 * 2. the staircase is flattened, jointed and ripped along its length into columns, and the columns
 *    are glued side by side along the board, every other one turned over and each slid along its
 *    length so its stripes meet its neighbour's at the seam.
 *
 * The width is exact: an even number of columns share it. The length is trimmed from the middle of
 * the columns, square, past their angled and slid ends.
 */
class ChevronBuilder(private val pattern: PatternSpec.Chevron) : PatternBuilder {
  override fun build(
    mode: GrainMode,
    target: Dimensions,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): BuildOutcome {
    validate(mode, target, pattern)?.let {
      return BuildOutcome.Failed(it)
    }
    val fit = ChevronFit(pattern, target, profile)
    val written = ChevronWriter(pattern, fit, target, profile).write()
    val species = pattern.strips.map { it.speciesId }
    return written.toOutcome(
      target,
      emptyList(),
      stripeRoles(species, pattern.strips.map { it.width }),
    )
  }
}

/**
 * A chevron's sizes, from the design's "Chevron" formulas. Every shop number is a [Length]; each
 * one that comes from the angle is worked out in `Double` and rounded to the nanometre once, here.
 *
 * Across the staircase, measured from the line through its inner corners on one side, the jointing
 * cut takes the first kerf, then each column lies a kerf after the one before, and a last kerf cuts
 * the far stepped edge off: so the staircase's usable width `(W1 − s)·cos α` must hold the columns
 * and `K + 1` kerfs.
 */
internal class ChevronFit(
  pattern: PatternSpec.Chevron,
  target: Dimensions,
  profile: ShopProfile,
) {
  private val kerf = profile.kerf
  private val angleDegrees = pattern.angleDegrees

  /** p: one stripe period across. */
  val period: Length = pattern.strips.map { it.width }.sum()

  /** K: an even number of columns, so the V's are symmetrical, as near the target as that gets. */
  val columns: Int = 2 * roundedCount(target.width, pattern.targetColumn * 2)

  /**
   * Each column as ripped: the board's width shared evenly, the outer two `e` wider for trimming.
   */
  val columnWidths: List<Length> =
    withSideTrim(splitEvenly(target.width, columns), profile.edgeTrimPerSide)

  /** m: the fewest periods a row shifts that make the row `r = m·p / tan α` at least 1" deep. */
  val periodsPerRow: Int = generateSequence(1) { it + 1 }.first { rowHeightFor(it) >= MIN_ROW }

  /** r: each row's depth, which panel 1 is flattened to. */
  val rowHeight: Length = rowHeightFor(periodsPerRow)

  /** s = m·p: whole periods, so every stripe runs straight on from row to row. */
  val shift: Length = period * periodsPerRow

  // The staircase's own direction, from the shift and the row height as the shop makes them, so
  // the columns are laid out along the staircase as it is built.
  private val rise = hypot(shift.nm, rowHeight.nm)

  /** sin α, cos α and tan α of the staircase's direction from the stripes. */
  val sin: Double = shift.nm / rise
  val cos: Double = rowHeight.nm / rise
  val tan: Double = shift.nm / rowHeight.nm

  /** Along a column's edge the stripe crossings repeat every `p / sin α`, in nanometres. */
  val repeat: Double = period.nm / sin

  /** Where each column starts across the staircase: a kerf after the cut before it. */
  val columnStarts: List<Length> =
    columnWidths.runningFold(kerf) { start, width -> start + width + kerf }.dropLast(1)

  /** W1 = s + (Σ column widths + (K + 1)·k) / cos α, before rounding up to whole strips. */
  val requiredWidth: Length =
    shift + Length(ceil((columnWidths.sum() + kerf * (columns + 1)).nm / cos).toLong())

  /** Panel 1's strips: the period repeated until it is at least [requiredWidth] wide. */
  val panelStrips: List<Strip> = stripsCovering(pattern.strips, requiredWidth)

  /**
   * N: enough rows that every column runs `L + 2e` square once its angled end (`c_outer·tan α` of
   * its length) and its slide (under `p / sin α`) are taken off.
   */
  val rows: Int =
    ceil(
        ((target.length + profile.edgeTrimPerSide * 2).nm + columnWidths.max().nm * tan + repeat) /
          rise,
      )
      .toInt()

  /** Each column's length along the staircase, `N·r / cos α`. */
  val columnLength: Length = Length((rows * rise).roundToLong())

  /**
   * How far each column slides along its length, from its first end's tip, so that its stripe
   * crossings meet those of the column before it at their seam. Column 0 stays put; column `j`'s
   * crossings start `(Δu / tan α + Δa·tan α)` along from `j − 1`'s, where `Δu` is how far apart
   * their touching edges were across the staircase and `Δa` their starts, which the slide takes
   * back, a whole number of repeats aside.
   */
  val slides: List<Length> = slidesOf()

  private fun rowHeightFor(m: Int): Length =
    if (angleDegrees == EXACT_DEGREES) period * m
    else Length((period.nm * m / tan(angleDegrees * PI / HALF_TURN_DEGREES)).roundToLong())

  private fun slidesOf(): List<Length> {
    val ends = columnStarts.zip(columnWidths) { start, width -> start + width }
    val slides = mutableListOf(Length.ZERO)
    for (j in 1 until columns) {
      // An odd column is turned over, so it meets the one before along both their start edges;
      // an even one along both their far edges.
      val edges = if (j % 2 == 1) columnStarts else ends
      val apart =
        (edges[j] - edges[j - 1]).nm / tan + (columnStarts[j] - columnStarts[j - 1]).nm * tan
      slides += wrapped(slides.last().nm + apart)
    }
    return slides
  }

  /** [x] less whole repeats, in [0, repeat); a value within half a nanometre of a repeat is 0. */
  private fun wrapped(x: Double): Length {
    var y = x % repeat
    if (y < 0) y += repeat
    if (y >= repeat - HALF_NM) y -= repeat
    return Length(y.roundToLong())
  }

  private companion object {
    const val HALF_NM = 0.5
  }
}

/** The period's strips repeated, in order, until they are at least [width] wide. */
private fun stripsCovering(period: List<Strip>, width: Length): List<Strip> {
  val strips = mutableListOf<Strip>()
  var total = Length.ZERO
  while (total < width) {
    val next = period[strips.size % period.size]
    strips += next
    total += next.width
  }
  return strips
}

/**
 * Writes the two generations. The staircase keeps panel 1's coordinates, x across and y up the
 * rows, row `i` moved `(i·s, i·r)`. Across the staircase a point is `u = x·cos α − y·sin α` from
 * the line through its inner corners, and along it `v = x·sin α + y·cos α`; on the board a column
 * runs along x by `v` and across y by `u`, reversed for an upright column and as is for a turned
 * one.
 */
private class ChevronWriter(
  private val pattern: PatternSpec.Chevron,
  private val fit: ChevronFit,
  private val actual: Dimensions,
  private val profile: ShopProfile,
) {
  private val writer = RecipeWriter()
  private val kerf = profile.kerf
  private val method = profile.endGrainFlattening
  private val allowance = profile.finalFlattenAllowance()

  /** The slices carry the staircase's flattening as well as the board's. */
  private val sliceThickness = actual.thickness + allowance * 2
  private val flattening = longGrainFlattening(fit.panelStrips.map { it.width }.sum(), profile)

  fun write(): Written {
    val limit = splitLimit(flattening, endGrainPanel = true, profile)
    val groups = splitPanel(fit.panelStrips.map { it.width }, limit) ?: return noValidSplit(limit)
    val names = subPanelNames(PANEL_1, groups.size)
    millPanel1(groups, names)
    for (name in names) {
      writer.add(Step.FlattenLongGrain(name, fit.rowHeight, flattening.allowance, flattening))
    }
    for (name in names) {
      val slices = List(fit.rows) { "$name/$it" }
      writer.add(
        Step.Crosscut(name, fit.rows, sliceThickness, kerf, slices, depth = fit.rowHeight),
      )
    }
    glueStaircase(names)
    // Half the allowance from each face, so the board's own flattening has the other allowance.
    writer.add(Step.FlattenEndGrain(PANEL_2, method, allowance / 2, bothFaces = true))
    ripColumns()
    glueColumns()
    return recipeWithinLimits(writer.recipe(BOARD, View.END_GRAIN_FACE), profile)
  }

  private fun millPanel1(groups: List<IntRange>, names: List<String>) {
    val woods = pattern.strips.map { it.speciesId }.distinct()
    val panelOf = panelOfEach(groups, names)
    val length = max((sliceThickness + kerf) * fit.rows + profile.endTrim, profile.minPanelLength)
    val columns =
      fit.panelStrips.mapIndexed { i, strip ->
        val spec = StripSpec(strip.speciesId, StripRole.PLAIN, woods.indexOf(strip.speciesId), i)
        val target = MillTarget(panelOf[i], fit.rowHeight + flattening.allowance, length)
        listOf(writer.mill(spec, strip.width, target))
      }
    writer.panel(PANEL_1, columns, groups, names)
  }

  /** Each row is one slice of every sub-panel, which keep panel 1's coordinates. */
  private fun glueStaircase(names: List<String>) {
    val placements =
      (0 until fit.rows).flatMap { i ->
        val t = Affine2.translate((fit.shift * i).nm, (fit.rowHeight * i).nm)
        names.map { Placement("$it/$i", t) }
      }
    writer.add(Step.Glue(PANEL_2, placements, ArrangeRule.STAIRCASE))
  }

  /**
   * The jointing cut, the rips between columns and the cut off the far stepped edge, each down the
   * middle of its kerf. The lines point down the staircase, so their normal points across it and
   * the pieces come off in order: the stepped edge, the columns, the far stepped edge.
   */
  private fun ripColumns() {
    val down = Vec2(-fit.sin, -fit.cos)
    val half = kerf.nm / 2
    val offsets =
      listOf(half) + fit.columnStarts.zip(fit.columnWidths) { a, w -> (a + w).nm + half }
    val lines = offsets.map { RipLine(Vec2(it * fit.cos, -it * fit.sin), down) }
    val names = listOf("$PANEL_2/edge") + columnNames() + "$PANEL_2/far-edge"
    val depth = actual.thickness + allowance
    writer.add(Step.RipAssembly(PANEL_2, lines, kerf, names, depth))
  }

  private fun columnNames() = List(fit.columns) { "$PANEL_2/$it" }

  /**
   * Column `j` goes across the board from the sum of the columns before it, and along it so that
   * its first end's tip, at `v = a_j·tan α`, lies at its slide.
   */
  private fun glueColumns() {
    var across = Length.ZERO
    val placements =
      columnNames().mapIndexed { j, name ->
        val start = fit.columnStarts[j]
        val along = fit.slides[j].nm - start.nm * fit.tan
        val s = fit.sin
        val c = fit.cos
        val t =
          if (j % 2 == 1) Affine2(s, c, c, -s, along, (across - start).nm)
          else Affine2(s, c, -c, s, along, (across + start + fit.columnWidths[j]).nm)
        across += fit.columnWidths[j]
        Placement(name, t)
      }
    writer.add(Step.Glue(BOARD, placements, ArrangeRule.COLUMNS_MIRRORED_AND_SLID, fit.slides))
    writer.add(Step.FlattenEndGrain(BOARD, method, allowance))
    writer.add(Step.Trim(BOARD, keep(), ends = true))
  }

  /**
   * The finished board, centred along the length every column covers square: from past the last of
   * their angled first ends to the first of their far ends.
   */
  private fun keep(): Rect2 {
    val square = fit.slides.indices.maxOf { fit.slides[it].nm + fit.columnWidths[it].nm * fit.tan }
    val far = fit.columnLength.nm + fit.slides.minOf { it.nm }
    val x0 = Length(((square + far - actual.length.nm) / 2).roundToLong())
    val e = profile.edgeTrimPerSide
    return Rect2(x0.nm, e.nm, (x0 + actual.length).nm, (e + actual.width).nm)
  }
}
