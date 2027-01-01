package com.gindin.graincraft.core.design

import com.gindin.graincraft.core.units.Length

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

/** Thick enough for end grain, and offered for edge grain too. */
private val THICK_SIZES =
  listOf(
    Dimensions(Length.inches(18), Length.inches(12), Length.inches(1, 1, 2)),
    Dimensions(Length.inches(16), Length.inches(10), Length.inches(1, 1, 4)),
    Dimensions(Length.inches(24), Length.inches(16), Length.inches(1, 3, 4)),
  )

/**
 * Face-grain boards are thinner, and these are sized so the default shop can stripe or bookmatch
 * them: a bookmatch there is at most 13/16" thick, so its blank comes from 8/4 stock, and at most
 * 11-3/4" wide, so its halves fit under a 6" resaw.
 */
private val FACE_GRAIN_SIZES =
  listOf(
    Dimensions(Length.inches(18), Length.inches(11), Length.inches(0, 3, 4)),
    Dimensions(Length.inches(16), Length.inches(10), Length.inches(0, 3, 4)),
    Dimensions(Length.inches(12), Length.inches(8), Length.inches(0, 5, 8)),
  )

/** The sizes suggested for a new board of [mode], in whole inches long and wide. */
fun suggestedSizes(mode: GrainMode): List<Dimensions> =
  if (mode == GrainMode.FACE_GRAIN) FACE_GRAIN_SIZES else THICK_SIZES
