package com.jaygindin.graincraft.app.ui.library

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.units.Length

internal class SizePreset(val tag: String, val size: Dimensions?)

private fun size(l: Length, w: Length, t: Length) = Dimensions(l, w, t)

private val CUSTOM = SizePreset("custom", null)

/** Thick enough for end grain, and offered for edge grain too. */
private val THICK_PRESETS =
  listOf(
    SizePreset(
      "18x12",
      size(Length.inches(18), Length.inches(12), Length.inches(1, 1, 2)),
    ),
    SizePreset(
      "16x10",
      size(Length.inches(16), Length.inches(10), Length.inches(1, 1, 4)),
    ),
    SizePreset(
      "24x16",
      size(Length.inches(24), Length.inches(16), Length.inches(1, 3, 4)),
    ),
    CUSTOM,
  )

/**
 * Face-grain boards are thinner, and these are sized so the default shop can stripe or bookmatch
 * them: a bookmatch there is at most 13/16" thick, so its blank comes from 8/4 stock, and at most
 * 11-3/4" wide, so its halves fit under a 6" resaw.
 */
private val FACE_PRESETS =
  listOf(
    SizePreset(
      "18x11",
      size(Length.inches(18), Length.inches(11), Length.inches(0, 3, 4)),
    ),
    SizePreset(
      "16x10",
      size(Length.inches(16), Length.inches(10), Length.inches(0, 3, 4)),
    ),
    SizePreset(
      "12x8",
      size(Length.inches(12), Length.inches(8), Length.inches(0, 5, 8)),
    ),
    CUSTOM,
  )

/** The sizes offered for a board of [mode]. */
internal fun sizePresets(mode: GrainMode): List<SizePreset> =
  if (mode == GrainMode.FACE_GRAIN) FACE_PRESETS else THICK_PRESETS
