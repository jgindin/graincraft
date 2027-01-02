package com.gindin.graincraft.app.ui.library

import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.suggestedSizes
import com.gindin.graincraft.core.units.Length

internal class SizePreset(val tag: String, val size: Dimensions?)

private val CUSTOM = SizePreset("custom", null)

/**
 * The sizes offered for a board of [mode]: those suggested, tagged like `18x12`, and a custom one.
 */
internal fun sizePresets(mode: GrainMode): List<SizePreset> = PRESETS.getValue(mode)

private val PRESETS: Map<GrainMode, List<SizePreset>> =
  GrainMode.entries.associateWith { mode ->
    suggestedSizes(mode).map {
      SizePreset("${wholeInches(it.length)}x${wholeInches(it.width)}", it)
    } + CUSTOM
  }

private fun wholeInches(length: Length) = length.nanometres / Length.NM_PER_INCH
