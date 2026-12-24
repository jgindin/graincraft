package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.recipe.RecipeError
import com.jaygindin.graincraft.core.units.Length

/** Why a design cannot be turned into a build plan. */
sealed interface CompileError {
  data class OutOfRange(val field: String, val min: Length, val max: Length) : CompileError

  /** The pattern can't be built in `mode`; only stripes are built in every grain. */
  data class PatternNotAllowedInGrain(val mode: GrainMode) : CompileError

  data object NoStrips : CompileError

  data class NonPositiveWidth(val stripIndex: Int) : CompileError

  /** A strip, as drawn or once fitted to the board's width, is outside the buildable range. */
  data class StripOutOfRange(val stripIndex: Int, val min: Length, val max: Length) : CompileError

  /** A pattern's cells are outside what it can build: how many there are, or their size. */
  sealed interface CellError : CompileError

  /** A basketweave cell holds fewer than `min` or more than `max` strips. */
  data class CellStripCount(val min: Int, val max: Int) : CellError

  /** A pixel grid's `field` (columns, rows or palette) counts fewer than `min` or over `max`. */
  data class GridCountOutOfRange(val field: String, val min: Int, val max: Int) : CellError

  /** A pixel grid's cells, the board's width over its columns, are narrower than `min`. */
  data class CellTooSmall(val min: Length) : CellError

  /** A pixel grid holds `actual` cells where its columns and rows make `expected`. */
  data class GridCellCount(val expected: Int, val actual: Int) : CellError

  /** Cell `cellIndex` (row by row, from 0) holds no index into the palette. */
  data class PaintOutOfPalette(val cellIndex: Int) : CellError

  /** A chaotic board's species or strip widths are outside what it can build. */
  sealed interface ChaoticError : CompileError

  /** A chaotic board has fewer than `min` or more than `max` species. */
  data class SpeciesCount(val min: Int, val max: Int) : ChaoticError

  /** No whole sixteenth of an inch lies from `min` to `max`, so no strip width can be drawn. */
  data class WidthRangeEmpty(val min: Length, val max: Length) : ChaoticError

  /** A chevron's stripe period or angle is outside what it can build. */
  sealed interface ChevronError : CompileError

  /** A chevron's stripe period holds fewer than `min` or more than `max` strips. */
  data class StripeCount(val min: Int, val max: Int) : ChevronError

  /** A chevron's stripe angle is not a whole number of degrees from `min` to `max`. */
  data class AngleOutOfRange(val min: Int, val max: Int) : ChevronError

  data class NonPositiveDimension(val field: String) : CompileError

  data class UnknownSpecies(val id: String) : CompileError

  data class NoValidSplit(val panel: String, val limit: Length) : CompileError

  /**
   * A face-grain board's strips, milled `thickness` thick (`T` plus the flatten allowance), are
   * thicker than the `thickest` surfaced stock; face-grain strips are never laminated.
   */
  data class FaceGrainTooThick(val thickness: Length, val thickest: Length) : CompileError

  /** The shop can't resaw a bookmatch's blank. */
  sealed interface BookmatchError : CompileError

  /** A bookmatch's halves, each `half` wide, stand taller on edge than the bandsaw resaws. */
  data class ResawTooTall(val half: Length, val capacity: Length) : BookmatchError

  /**
   * A bookmatch `thickness` thick is resawn from a blank `blank` thick, thicker than the `thickest`
   * surfaced stock.
   */
  data class BookmatchBlankTooThick(
    val thickness: Length,
    val blank: Length,
    val thickest: Length,
  ) : BookmatchError

  /**
   * A bookmatch's halves, each `half` wide, are wider than the `limit` the flattening tool takes. A
   * half is one board, so the panel can't be split any further.
   */
  data class HalfTooWideToFlatten(val half: Length, val limit: Length) : BookmatchError

  /** A bookmatch is resawn on a bandsaw, and the shop has none. */
  data object NoBandsaw : BookmatchError

  /** A cut in `step` needs the blade tilted more than the saw does. */
  data class BladeTiltTooSteep(val step: String, val needed: Double, val max: Double) : CompileError

  /** A cut in `step` is deeper than the saw cuts, at the tilt it is made at. */
  data class CutTooDeep(val step: String, val depth: Length, val max: Length) : CompileError

  /**
   * The pattern's recipe did not run. Builders write only recipes that run, so this is a bug the
   * tests catch, never a fault in the design.
   */
  data class RecipeFailed(val error: RecipeError) : CompileError
}
