package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.units.Length

/** A chaotic board's strips, from 1/4" so they stay gluable, and its rows' shift either way. */
internal val CHAOS_WIDTH = Length.inches(0, 1, 4)..Length.inches(2)
internal val CHAOS_SHIFT = Length.ZERO..Length.inches(2)
private val CHAOS_SPECIES = 2..4

/** A strip width in whole sixteenths of an inch, the unit a chaotic board's widths are drawn in. */
internal val SIXTEENTH = Length.inches(0, 1, 16)

internal fun chaoticError(pattern: PatternSpec.Chaotic): CompileError? =
  if (pattern.species.size !in CHAOS_SPECIES) {
    CompileError.SpeciesCount(CHAOS_SPECIES.first, CHAOS_SPECIES.last)
  } else {
    element("minWidth", pattern.minWidth, CHAOS_WIDTH)
      ?: element("maxWidth", pattern.maxWidth, CHAOS_WIDTH)
      ?: CompileError.WidthRangeEmpty(pattern.minWidth, pattern.maxWidth).takeIf {
        pattern.widthSixteenths().isEmpty()
      }
      ?: rangeError("maxShift", pattern.maxShift, CHAOS_SHIFT)
      ?: element("rowHeight", pattern.rowHeight, BLOCK_RANGE)
  }

/**
 * The strip widths a chaotic board draws from, in sixteenths: from the first whole sixteenth at or
 * above the minimum to the last at or below the maximum.
 */
internal fun PatternSpec.Chaotic.widthSixteenths(): IntRange {
  val unit = SIXTEENTH.nanometres
  val first = -(-minWidth.nanometres).floorDiv(unit)
  val last = maxWidth.nanometres.floorDiv(unit)
  return first.toInt()..last.toInt()
}

/** The largest shift, in whole sixteenths, that is no more than the maximum. */
internal fun PatternSpec.Chaotic.shiftSixteenths(): Int =
  maxShift.nanometres.floorDiv(SIXTEENTH.nanometres).toInt()
