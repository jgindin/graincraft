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
  BOOKMATCH,
}

/**
 * The grains a pattern can be built in. Stripes are long strips glued side by side, which any grain
 * can be; a bookmatch shows the wide faces of one resawn board, so it is face grain only; the rest
 * need end-to-end glue joints, so they are end grain only.
 */
val PatternKind.modes: Set<GrainMode>
  get() =
    when (this) {
      PatternKind.STRIPES -> GrainMode.entries.toSet()
      PatternKind.BOOKMATCH -> setOf(GrainMode.FACE_GRAIN)
      PatternKind.CHECKERBOARD,
      PatternKind.BRICK,
      PatternKind.BASKETWEAVE,
      PatternKind.PIXEL_GRID,
      PatternKind.CHAOTIC,
      PatternKind.CHEVRON,
      PatternKind.TUMBLING_CUBES -> setOf(GrainMode.END_GRAIN)
    }
