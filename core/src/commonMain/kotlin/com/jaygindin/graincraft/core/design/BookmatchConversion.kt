package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.fabrication.SEAM_RANGE

/**
 * Stripes become a bookmatch of their first wood, with their first narrow accent strip (a wood only
 * in strips under 1/2") as the seam, its width kept within a seam's bounds; any other pattern, and
 * stripes with no strips, give the default bookmatch [made] in their woods.
 */
internal fun bookmatchFrom(from: PatternSpec, made: PatternSpec.Bookmatch): PatternSpec.Bookmatch {
  if (from !is PatternSpec.Stripes || from.strips.isEmpty()) return made
  val first = from.strips.first().speciesId
  val accent =
    from.strips.firstOrNull { strip ->
      strip.speciesId != first &&
        from.strips.filter { it.speciesId == strip.speciesId }.all { it.width < ACCENT_BELOW }
    }
  return PatternSpec.Bookmatch(
    first,
    accent?.let { it.copy(width = it.width.coerceIn(SEAM_RANGE)) },
  )
}
