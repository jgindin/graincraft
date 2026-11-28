package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.fabrication.BASKETWEAVE_CELL
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.abs

val PatternSpec.kind: PatternKind
  get() =
    when (this) {
      is PatternSpec.Stripes -> PatternKind.STRIPES
      is PatternSpec.Checkerboard -> PatternKind.CHECKERBOARD
      is PatternSpec.Brick -> PatternKind.BRICK
      is PatternSpec.Basketweave -> PatternKind.BASKETWEAVE
      is PatternSpec.PixelGrid -> PatternKind.PIXEL_GRID
    }

/**
 * The woods the pattern uses, each once, in role order: strips from first to last, the two
 * checkerboard woods, the brick then the mortar, a basketweave cell's strips from first to last, a
 * pixel grid's palette in order (used or not).
 */
fun PatternSpec.woodIds(): List<String> =
  when (this) {
    is PatternSpec.Stripes -> strips.map { it.speciesId }
    is PatternSpec.Checkerboard -> listOf(speciesA, speciesB)
    is PatternSpec.Brick -> listOf(brickSpecies, mortarSpecies)
    is PatternSpec.Basketweave -> cellStrips
    is PatternSpec.PixelGrid -> palette
  }.distinct()

/**
 * The pattern with [woods] set role by role, in the order [roleWoods] reports: a wood replaces
 * every strip of the role it takes the place of. A list shorter than the roles leaves the later
 * roles as they were; extra entries are ignored.
 */
fun PatternSpec.withWoods(woods: List<String>): PatternSpec =
  when (this) {
    is PatternSpec.Stripes -> {
      val replace = replacementOf(woods)
      copy(strips = strips.map { it.copy(speciesId = replace(it.speciesId)) })
    }
    is PatternSpec.Basketweave -> copy(cellStrips = cellStrips.map(replacementOf(woods)))
    is PatternSpec.Checkerboard ->
      copy(speciesA = woods.getOrElse(0) { speciesA }, speciesB = woods.getOrElse(1) { speciesB })
    is PatternSpec.Brick ->
      copy(
        brickSpecies = woods.getOrElse(0) { brickSpecies },
        mortarSpecies = woods.getOrElse(1) { mortarSpecies },
      )
    is PatternSpec.PixelGrid ->
      copy(palette = palette.mapIndexed { i, id -> woods.getOrElse(i) { id } })
  }

/** Each of the pattern's distinct woods, mapped to the wood that takes its role in [woods]. */
private fun PatternSpec.replacementOf(woods: List<String>): (String) -> String {
  val replacement =
    roleWoods().withIndex().associate { (i, id) -> id to (woods.getOrNull(i) ?: id) }
  return replacement::getValue
}

/**
 * One wood per wood role of the pattern's build, in role order, repeats kept: the two checkerboard
 * woods, the brick then the mortar (which may be the same wood), for stripes and basketweave each
 * species once in strip order, and a pixel grid's palette entry by entry, as their builders declare
 * their roles.
 */
fun PatternSpec.roleWoods(): List<String> =
  when (this) {
    is PatternSpec.Stripes -> woodIds()
    is PatternSpec.Checkerboard -> listOf(speciesA, speciesB)
    is PatternSpec.Brick -> listOf(brickSpecies, mortarSpecies)
    is PatternSpec.Basketweave -> woodIds()
    is PatternSpec.PixelGrid -> palette
  }

private const val DEFAULT_STRIPS = 7
private const val BRICK_WIDTH_INCHES = 3
private val DEFAULT_CELL = Length.inches(1, 1, 2)
private val DEFAULT_MORTAR = Length.inches(0, 1, 4)

// Used only when a pattern with no woods at all (empty stripes) is converted.
private val FALLBACK_WOODS = listOf("black-walnut", "hard-maple")

/**
 * A sensible starting pattern for [kind] in common sizes. The roles take [woods] in order and
 * repeat the list when it is shorter than the roles: stripes alternate through it, a checkerboard
 * takes the first two, a brick takes the brick then the mortar, a basketweave cell is the first
 * wood either side of the second, and a pixel grid is a diamond of the second wood on the first.
 */
fun defaultPattern(kind: PatternKind, woods: List<String>): PatternSpec {
  require(woods.isNotEmpty()) { "a pattern needs at least one wood" }
  fun wood(i: Int) = woods[i % woods.size]
  return when (kind) {
    PatternKind.STRIPES ->
      PatternSpec.Stripes(List(DEFAULT_STRIPS) { Strip(wood(it), DEFAULT_CELL) })
    PatternKind.CHECKERBOARD -> PatternSpec.Checkerboard(wood(0), wood(1), DEFAULT_CELL)
    PatternKind.BRICK ->
      PatternSpec.Brick(
        wood(0),
        wood(1),
        targetBrickWidth = Length.inches(BRICK_WIDTH_INCHES),
        targetBrickHeight = DEFAULT_CELL,
        mortarWidth = DEFAULT_MORTAR,
      )
    PatternKind.BASKETWEAVE ->
      PatternSpec.Basketweave(listOf(wood(0), wood(1), wood(0)), DEFAULT_CELL)
    PatternKind.PIXEL_GRID -> diamond(listOf(wood(0), wood(1)))
  }
}

private const val GRID_COLUMNS = 12
private const val GRID_ROWS = 16

/**
 * A diamond of the second wood on the first, 12 cells across and 16 along: 1" cells on a 16 × 12
 * board. A cell is in the diamond when its centre is within six cells of the grid's centre, counted
 * along and across, so the diamond is the same turned end for end or side to side.
 */
private fun diamond(palette: List<String>): PatternSpec.PixelGrid {
  val cells =
    List(GRID_COLUMNS * GRID_ROWS) { i ->
      val along = abs(2 * (i / GRID_COLUMNS) + 1 - GRID_ROWS)
      val across = abs(2 * (i % GRID_COLUMNS) + 1 - GRID_COLUMNS)
      if (along + across <= GRID_COLUMNS) 1 else 0
    }
  return PatternSpec.PixelGrid(GRID_COLUMNS, GRID_ROWS, palette, cells)
}

/**
 * Turns [from] into a pattern of kind [to], so that switching patterns keeps the user's woods.
 *
 * - Roles take [woodIds] of [from] in order and repeat it when it is shorter.
 * - The row height of an end-grain board, a checkerboard's cell, a brick's height and a basketweave
 *   cell are the same measurement, so they carry across each other, a basketweave cell kept within
 *   its bounds. Every other size (strip widths, brick width, mortar) is the target's default.
 * - A pixel grid has no cell size of its own (its cells are the board's width over its columns), so
 *   it gives and takes none: converting to one gives the default grid in the source's woods.
 * - Converting to the pattern's own kind returns it unchanged.
 */
fun convertPattern(from: PatternSpec, to: PatternKind): PatternSpec {
  if (from.kind == to) return from
  val made = defaultPattern(to, from.woodIds().ifEmpty { FALLBACK_WOODS })
  val row = rowSizeOf(from)
  return when (made) {
    is PatternSpec.Stripes -> made.copy(rowHeight = row)
    is PatternSpec.Checkerboard -> made.copy(targetCell = row)
    is PatternSpec.Brick -> made.copy(targetBrickHeight = row)
    is PatternSpec.Basketweave -> made.copy(targetCell = row.coerceIn(BASKETWEAVE_CELL))
    is PatternSpec.PixelGrid -> made
  }
}

private fun rowSizeOf(pattern: PatternSpec): Length =
  when (pattern) {
    is PatternSpec.Stripes -> pattern.rowHeight
    is PatternSpec.Checkerboard -> pattern.targetCell
    is PatternSpec.Brick -> pattern.targetBrickHeight
    is PatternSpec.Basketweave -> pattern.targetCell
    is PatternSpec.PixelGrid -> DEFAULT_CELL
  }
