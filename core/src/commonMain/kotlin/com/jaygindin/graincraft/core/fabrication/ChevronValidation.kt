package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.sum
import kotlin.math.PI
import kotlin.math.roundToLong
import kotlin.math.tan

/**
 * A chevron's stripes are cut on the angle, so they are kept from 1/8" up to stay gluable, and a
 * stripe period holds 2 to 8 of them.
 */
internal val CHEVRON_STRIP = Length.inches(0, 1, 8)..STRIP_RANGE.endInclusive
private val CHEVRON_STRIPS = 2..8

/**
 * Columns from 1/2" to 4": a narrower column is hard to rip and glue, a wider one hides the V's.
 */
internal val CHEVRON_COLUMN = Length.inches(0, 1, 2)..Length.inches(4)

/** Below 30° the columns get very long, and above 60° the V's are nearly flat. */
internal val CHEVRON_ANGLE = 30..60

/**
 * The longest stripe period a conversion carries into a chevron: at the default 45° the rows are a
 * period deep, so a longer one would need a cut deeper than a common saw's 3".
 */
private val MAX_CARRIED_PERIOD = Length.inches(3)

internal fun chevronError(pattern: PatternSpec.Chevron): CompileError? {
  val strips = pattern.strips
  val bad = strips.indexOfFirst { it.width <= Length.ZERO }
  val outside = strips.indexOfFirst { it.width !in CHEVRON_STRIP }
  return when {
    strips.size !in CHEVRON_STRIPS ->
      CompileError.StripeCount(CHEVRON_STRIPS.first, CHEVRON_STRIPS.last)
    bad >= 0 -> CompileError.NonPositiveWidth(bad)
    outside >= 0 ->
      CompileError.StripOutOfRange(outside, CHEVRON_STRIP.start, CHEVRON_STRIP.endInclusive)
    else ->
      element("targetColumn", pattern.targetColumn, CHEVRON_COLUMN)
        ?: CompileError.AngleOutOfRange(CHEVRON_ANGLE.first, CHEVRON_ANGLE.last).takeIf {
          pattern.angleDegrees !in CHEVRON_ANGLE
        }
  }
}

/** Whether `strips` make a stripe period a chevron builds at its default angle. */
internal fun chevronStripsFit(strips: List<Strip>): Boolean =
  strips.size in CHEVRON_STRIPS &&
    strips.all { it.width in CHEVRON_STRIP } &&
    strips.map { it.width }.sum() <= MAX_CARRIED_PERIOD

/** At 45° tan α is 1, so the row height is a whole number of stripe periods, exactly. */
private const val EXACT_DEGREES = 45
private const val HALF_TURN_DEGREES = 180.0

/** Rows at least this deep, so the slices are stiff enough to glue up as a staircase. */
private val MIN_ROW = Length.inches(1)

/** r = m·p / tan α: the depth of a row that shifts `periods` stripe periods `period` across. */
internal fun chevronRowHeight(period: Length, angleDegrees: Int, periods: Int): Length =
  if (angleDegrees == EXACT_DEGREES) period * periods
  else
    Length(
      (period.nanometres.toDouble() * periods / tan(angleDegrees * PI / HALF_TURN_DEGREES))
        .roundToLong(),
    )

/** m: the fewest periods a row shifts that make the row at least 1" deep. */
internal fun chevronPeriodsPerRow(period: Length, angleDegrees: Int): Int =
  generateSequence(1) { it + 1 }.first { chevronRowHeight(period, angleDegrees, it) >= MIN_ROW }

/**
 * Whether `strips` make a stripe period a chevron at `angleDegrees` builds in `profile`'s shop: the
 * strips are in bounds, and the rows the builder makes are no deeper than the saw cuts. The editor
 * offers only the presets that do.
 */
fun chevronStripsBuild(strips: List<Strip>, angleDegrees: Int, profile: ShopProfile): Boolean {
  if (strips.size !in CHEVRON_STRIPS || strips.any { it.width !in CHEVRON_STRIP }) return false
  val period = strips.map { it.width }.sum()
  val row = chevronRowHeight(period, angleDegrees, chevronPeriodsPerRow(period, angleDegrees))
  return row <= profile.maxCutDepth
}
