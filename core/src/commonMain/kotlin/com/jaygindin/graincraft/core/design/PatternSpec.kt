package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.units.Length
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A strip of one species; `width` is the finished, visible width. */
@Serializable data class Strip(val speciesId: String, val width: Length)

/** A wood whose strips are all narrower than this is an accent. */
internal val ACCENT_BELOW = Length.inches(0, 1, 2)

@Serializable
sealed interface PatternSpec {
  /** `rowHeight` is the height of one row of an end-grain board and is unused for edge grain. */
  @Serializable
  @SerialName("stripes")
  data class Stripes(
    val strips: List<Strip>,
    val rowHeight: Length = Length.inches(1, 1, 2),
  ) : PatternSpec

  @Serializable
  @SerialName("checkerboard")
  data class Checkerboard(val speciesA: String, val speciesB: String, val targetCell: Length) :
    PatternSpec

  @Serializable
  @SerialName("brick")
  data class Brick(
    val brickSpecies: String,
    val mortarSpecies: String,
    val targetBrickWidth: Length,
    val targetBrickHeight: Length,
    val mortarWidth: Length,
  ) : PatternSpec

  /**
   * Square cells of `cellStrips` (one species per strip, equal widths), every other cell turned so
   * its strips run the other way, like a woven basket.
   */
  @Serializable
  @SerialName("basketweave")
  data class Basketweave(val cellStrips: List<String>, val targetCell: Length) : PatternSpec

  /**
   * A painted grid of square end-grain cells, `columns` across the width and `rows` along the
   * length. `cells` holds a palette index for each cell, row by row from the first row (at one end
   * of the board), each row from one side across.
   */
  @Serializable
  @SerialName("pixelGrid")
  data class PixelGrid(
    val columns: Int,
    val rows: Int,
    val palette: List<String>,
    val cells: List<Int>,
  ) : PatternSpec

  /**
   * Random-width strips of `species` (2 to 4, one wood role each), sliced into rows `rowHeight`
   * long, each row turned 180° or not and shifted up to `maxShift` across. Every width and every
   * row's draw follows from `seed` through the pinned generator in `SplitMix64.kt`.
   */
  @Serializable
  @SerialName("chaotic")
  data class Chaotic(
    val species: List<String>,
    val minWidth: Length,
    val maxWidth: Length,
    val maxShift: Length,
    val rowHeight: Length,
    val seed: Long,
  ) : PatternSpec

  /**
   * Columns of diagonal stripes along the board, every other column mirrored so the stripes meet in
   * V's across the width. `strips` are one stripe period (2 to 8 strips, at their finished widths),
   * `targetColumn` is the column width aimed for, and `angleDegrees` is the angle between the
   * stripes and the columns, a whole number of degrees from 30 to 60.
   */
  @Serializable
  @SerialName("chevron")
  data class Chevron(
    val strips: List<Strip>,
    val targetColumn: Length,
    val angleDegrees: Int = 45,
  ) : PatternSpec

  /**
   * Hexagons of three woods that read as stacked cubes: rhombi with 60° and 120° corners, `top` for
   * the cubes' tops, `left` and `right` for their sides. `targetEdge` is the cube edge aimed for,
   * from 1/2" to 2".
   */
  @Serializable
  @SerialName("tumblingCubes")
  data class TumblingCubes(
    val top: String,
    val left: String,
    val right: String,
    val targetEdge: Length,
  ) : PatternSpec

  /**
   * One board of `speciesId` resawn through its thickness and opened like a book, so the two
   * halves' figure mirrors across the middle, with an optional `seam` strip glued between them (a
   * finished width from 1/8" to 1"). Face grain only.
   */
  @Serializable
  @SerialName("bookmatch")
  data class Bookmatch(val speciesId: String, val seam: Strip? = null) : PatternSpec
}
