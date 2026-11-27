package com.jaygindin.graincraft.core.layout

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.units.Length

/** Which way the wood fibres run in a piece: `X` along the board's length, `Z` up out of it. */
enum class Fibre {
  X,
  Z,
}

/** A point on the finished board: `x` along its length, `y` across its width. */
data class Point(val x: Length, val y: Length)

/**
 * One visible piece of wood on the finished board's face.
 *
 * `sourceStrip` is the id of the milled strip it was cut from, and `transform` maps the strip to
 * the board, so pieces of one strip share its texture: on an end-grain face from the strip's
 * profile coordinates, on an edge-grain top from (along its length, across its profile).
 * `seedIndex` is the strip's position in panel 1, so pieces cut from the same strip share it; a
 * mortar-panel board has `-1 - subPanelIndex`. A wide edge-grain strip is laminated from two
 * boards, numbered by `laminationIndex`. `sliceIndex` counts the rows of the same kind (null for
 * edge grain, which is not sliced). `role` and `woodRole` say what the strip is in the pattern and
 * which of its woods.
 *
 * `sourceStripIndex` (the same as `seedIndex`), `flipped` and `shiftY` (the row's half turn and its
 * shift across the board, relative to the first row) are what the app still reads.
 */
data class Piece(
  val polygon: List<Point>,
  val speciesId: String,
  val fibre: Fibre,
  val sourceStrip: Int,
  val seedIndex: Int,
  val laminationIndex: Int,
  val sliceIndex: Int?,
  val role: StripRole,
  val woodRole: Int,
  val transform: Affine2,
  val panelName: String,
  val sourceStripIndex: Int,
  val flipped: Boolean,
  val shiftY: Length,
)

/** The finished board: its size and the pieces that tile `[0, L] × [0, W]`. */
data class BoardLayout(val size: Dimensions, val pieces: List<Piece>)
