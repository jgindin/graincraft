package com.jaygindin.graincraft.core.design

/** The pattern families a design can use. */
enum class PatternKind {
  STRIPES,
  CHECKERBOARD,
  BRICK,
  BASKETWEAVE,
  PIXEL_GRID,
  CHAOTIC,
  CHEVRON,
  TUMBLING_CUBES,
}

/**
 * True for the patterns that need end-to-end glue joints, so they are offered only in end grain.
 */
val PatternKind.endGrainOnly: Boolean
  get() =
    when (this) {
      PatternKind.STRIPES -> false
      PatternKind.CHECKERBOARD,
      PatternKind.BRICK,
      PatternKind.BASKETWEAVE,
      PatternKind.PIXEL_GRID,
      PatternKind.CHAOTIC,
      PatternKind.CHEVRON,
      PatternKind.TUMBLING_CUBES -> true
    }
