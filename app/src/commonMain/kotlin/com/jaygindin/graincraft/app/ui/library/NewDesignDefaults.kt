package com.jaygindin.graincraft.app.ui.library

import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.defaultPattern

private const val WALNUT = "black-walnut"
private const val MAPLE = "hard-maple"
private const val CHERRY = "american-cherry"

/**
 * The pattern a new design of [kind] starts with: contrasting woods (three for chaotic and cubes),
 * in common sizes.
 */
fun startingPattern(kind: PatternKind): PatternSpec =
  defaultPattern(
    kind,
    when (kind) {
      PatternKind.STRIPES,
      PatternKind.CHECKERBOARD,
      PatternKind.BASKETWEAVE,
      PatternKind.CHEVRON -> listOf(WALNUT, MAPLE)
      // Walnut, with no seam.
      PatternKind.BOOKMATCH -> listOf(WALNUT)
      // A walnut diamond on maple.
      PatternKind.PIXEL_GRID -> listOf(MAPLE, WALNUT)
      PatternKind.BRICK -> listOf(CHERRY, MAPLE)
      PatternKind.CHAOTIC -> listOf(WALNUT, MAPLE, CHERRY)
      // Maple tops on cherry and walnut sides, light to dark.
      PatternKind.TUMBLING_CUBES -> listOf(MAPLE, CHERRY, WALNUT)
    },
  )
