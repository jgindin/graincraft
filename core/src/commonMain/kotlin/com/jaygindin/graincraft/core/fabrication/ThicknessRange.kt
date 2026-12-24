package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.units.Length

private val THICKNESS_RANGE = Length.inches(0, 3, 4)..Length.inches(3)

/** Serving and cheese boards are often 1/2" to 5/8" thick, and a face-grain board can be. */
private val FACE_GRAIN_THICKNESS_RANGE = Length.inches(0, 1, 2)..Length.inches(3)

/**
 * The finished thicknesses a board of [mode] grain may have. Validation refuses any other, and the
 * new-design dialog offers these, so the two can't disagree.
 */
fun thicknessRange(mode: GrainMode): ClosedRange<Length> =
  if (mode == GrainMode.FACE_GRAIN) FACE_GRAIN_THICKNESS_RANGE else THICKNESS_RANGE
