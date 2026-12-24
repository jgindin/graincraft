package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.fabrication.BASKETWEAVE_CELL
import com.jaygindin.graincraft.core.fabrication.CUBE_EDGE
import com.jaygindin.graincraft.core.fabrication.chevronStripsFit
import com.jaygindin.graincraft.core.palette.toLab
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.WoodCatalog
import kotlin.math.abs

val PatternSpec.kind: PatternKind
  get() =
    when (this) {
      is PatternSpec.Stripes -> PatternKind.STRIPES
      is PatternSpec.Checkerboard -> PatternKind.CHECKERBOARD
      is PatternSpec.Brick -> PatternKind.BRICK
      is PatternSpec.Basketweave -> PatternKind.BASKETWEAVE
      is PatternSpec.PixelGrid -> PatternKind.PIXEL_GRID
      is PatternSpec.Chaotic -> PatternKind.CHAOTIC
      is PatternSpec.Chevron -> PatternKind.CHEVRON
      is PatternSpec.TumblingCubes -> PatternKind.TUMBLING_CUBES
      is PatternSpec.Bookmatch -> PatternKind.BOOKMATCH
    }

/**
 * The woods the pattern uses, each once, in role order: strips from first to last, the two
 * checkerboard woods, the brick then the mortar, a basketweave cell's strips from first to last, a
 * pixel grid's palette in order (used or not), a chaotic board's species in order, a chevron's
 * strips from first to last, the cubes' top, left and right, and a bookmatch's wood then its
 * seam's.
 */
fun PatternSpec.woodIds(): List<String> =
  when (this) {
    is PatternSpec.Stripes -> strips.map { it.speciesId }
    is PatternSpec.Checkerboard -> listOf(speciesA, speciesB)
    is PatternSpec.Brick -> listOf(brickSpecies, mortarSpecies)
    is PatternSpec.Basketweave -> cellStrips
    is PatternSpec.PixelGrid -> palette
    is PatternSpec.Chaotic -> species
    is PatternSpec.Chevron -> strips.map { it.speciesId }
    is PatternSpec.TumblingCubes -> listOf(top, left, right)
    is PatternSpec.Bookmatch -> roleWoods()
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
    is PatternSpec.Chevron -> {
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
    is PatternSpec.Chaotic ->
      copy(species = species.mapIndexed { i, id -> woods.getOrElse(i) { id } })
    is PatternSpec.TumblingCubes ->
      copy(
        top = woods.getOrElse(0) { top },
        left = woods.getOrElse(1) { left },
        right = woods.getOrElse(2) { right },
      )
    is PatternSpec.Bookmatch ->
      copy(
        speciesId = woods.getOrElse(0) { speciesId },
        seam = seam?.let { s -> s.copy(speciesId = woods.getOrElse(1) { s.speciesId }) },
      )
  }

/** Each of the pattern's distinct woods, mapped to the wood that takes its role in [woods]. */
private fun PatternSpec.replacementOf(woods: List<String>): (String) -> String {
  val replacement =
    roleWoods().withIndex().associate { (i, id) -> id to (woods.getOrNull(i) ?: id) }
  return replacement::getValue
}

/**
 * One wood per wood role of the pattern's build, in role order, repeats kept: the two checkerboard
 * woods, the brick then the mortar (which may be the same wood), for stripes, basketweave and
 * chevron each species once in strip order, a pixel grid's palette and a chaotic board's species
 * entry by entry, the cubes' top, left and right (repeats kept), and a bookmatch's wood then its
 * seam's when it has one (repeats kept), as their builders declare their roles.
 */
fun PatternSpec.roleWoods(): List<String> =
  when (this) {
    is PatternSpec.Stripes -> woodIds()
    is PatternSpec.Checkerboard -> listOf(speciesA, speciesB)
    is PatternSpec.Brick -> listOf(brickSpecies, mortarSpecies)
    is PatternSpec.Basketweave -> woodIds()
    is PatternSpec.PixelGrid -> palette
    is PatternSpec.Chaotic -> species
    is PatternSpec.Chevron -> woodIds()
    is PatternSpec.TumblingCubes -> listOf(top, left, right)
    is PatternSpec.Bookmatch -> listOfNotNull(speciesId, seam?.speciesId)
  }

private const val DEFAULT_STRIPS = 7
private const val BRICK_WIDTH_INCHES = 3
private val DEFAULT_CELL = Length.inches(1, 1, 2)
private val DEFAULT_MORTAR = Length.inches(0, 1, 4)
private val DEFAULT_STRIPE = Length.inches(0, 1, 2)

// Used only when a pattern with no woods at all (empty stripes) is converted.
internal val FALLBACK_WOODS = listOf("black-walnut", "hard-maple")

/**
 * A sensible starting pattern for [kind] in common sizes. The roles take [woods] in order and
 * repeat the list when it is shorter than the roles: stripes alternate through it, a checkerboard
 * takes the first two, a brick takes the brick then the mortar, a basketweave cell is the first
 * wood either side of the second, a pixel grid is a diamond of the second wood on the first, and a
 * chaotic board takes up to four of the distinct woods (the one wood twice when there is only one),
 * a chevron alternates 1/2" stripes of the first two in 1-1/2" columns at 45°, cubes with a 1" edge
 * take the distinct woods from lightest to darkest (see [cubes]), and a bookmatch is the first wood
 * with no seam.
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
    PatternKind.CHAOTIC -> chaos(woods.distinct().take(MAX_CHAOS_SPECIES).ifSingle { wood(0) })
    PatternKind.CHEVRON ->
      PatternSpec.Chevron(
        listOf(Strip(wood(0), DEFAULT_STRIPE), Strip(wood(1), DEFAULT_STRIPE)),
        DEFAULT_CELL,
      )
    PatternKind.TUMBLING_CUBES -> cubes(woods.distinct())
    PatternKind.BOOKMATCH -> PatternSpec.Bookmatch(wood(0))
  }
}

private val DEFAULT_EDGE = Length.inches(1)

/** A wood not in the catalog, a custom one, is taken as a middle tone. */
private const val UNKNOWN_LIGHTNESS = 50.0

/**
 * Cubes read as cubes when the tops are lightest and the sides step darker, so the woods go from
 * lightest to darkest by their catalog colour: the lightest on top, the darkest on the right side,
 * and the next lightest on the left (the darkest too when there are only two).
 */
private fun cubes(woods: List<String>): PatternSpec.TumblingCubes {
  val shades = woods.sortedByDescending {
    WoodCatalog.byId(it)?.raw?.base?.toLab()?.l ?: UNKNOWN_LIGHTNESS
  }
  return PatternSpec.TumblingCubes(
    top = shades.first(),
    left = shades.getOrElse(1) { shades.last() },
    right = shades.last(),
    targetEdge = DEFAULT_EDGE,
  )
}

private const val MAX_CHAOS_SPECIES = 4
private const val CHAOS_SEED = 168L

private fun List<String>.ifSingle(other: () -> String) = if (size == 1) this + other() else this

/**
 * Strips 1/2" to 1-1/2" and rows shifted up to 1", 1-1/2" long. The seed is fixed: on a 16 × 12
 * board in three woods it lays the woods in roughly equal shares, turns about half the rows and
 * leaves no strip under 1/4" at a trimmed side.
 */
private fun chaos(species: List<String>) =
  PatternSpec.Chaotic(
    species,
    minWidth = Length.inches(0, 1, 2),
    maxWidth = DEFAULT_CELL,
    maxShift = Length.inches(1),
    rowHeight = DEFAULT_CELL,
    seed = CHAOS_SEED,
  )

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
 * - The row height of an end-grain board (stripes or chaotic), a checkerboard's cell, a brick's
 *   height and a basketweave cell are the same measurement, so they carry across each other, a
 *   basketweave cell kept within its bounds. Every other size (strip widths, brick width, mortar, a
 *   chaotic board's widths and shift) and a chaotic board's seed are the target's default.
 * - A chevron's stripes are a stripe sequence like a stripes board's, so stripes carry their strips
 *   to a chevron when they make a stripe period it can build at its default angle; a chevron's
 *   column width means nothing to the other patterns.
 * - A tumbling cubes band is a row one and a half cube edges tall, so the row size carries across
 *   as that, the edge kept within its bounds.
 * - Stripes become a bookmatch of their first wood, with a seam of their first narrow accent strip
 *   (a wood only in strips under 1/2") when they have one, its width kept within a seam's bounds.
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
    is PatternSpec.Chaotic -> made.copy(rowHeight = row)
    is PatternSpec.Chevron ->
      if (from is PatternSpec.Stripes && chevronStripsFit(from.strips))
        made.copy(strips = from.strips)
      else made
    is PatternSpec.TumblingCubes ->
      made.copy(targetEdge = (row * 2 / BAND_EDGES).coerceIn(CUBE_EDGE))
    is PatternSpec.Bookmatch -> bookmatchFrom(from, made)
  }
}

/** A cubes band is three half edges tall. */
private const val BAND_EDGES = 3

private fun rowSizeOf(pattern: PatternSpec): Length =
  when (pattern) {
    is PatternSpec.Stripes -> pattern.rowHeight
    is PatternSpec.Checkerboard -> pattern.targetCell
    is PatternSpec.Brick -> pattern.targetBrickHeight
    is PatternSpec.Basketweave -> pattern.targetCell
    is PatternSpec.PixelGrid -> DEFAULT_CELL
    is PatternSpec.Chaotic -> pattern.rowHeight
    is PatternSpec.Chevron -> DEFAULT_CELL
    is PatternSpec.TumblingCubes -> pattern.targetEdge * BAND_EDGES / 2
    is PatternSpec.Bookmatch -> DEFAULT_CELL
  }
