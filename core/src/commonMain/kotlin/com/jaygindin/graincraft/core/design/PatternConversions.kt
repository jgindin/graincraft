package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.units.Length

val PatternSpec.kind: PatternKind
  get() =
    when (this) {
      is PatternSpec.Stripes -> PatternKind.STRIPES
      is PatternSpec.Checkerboard -> PatternKind.CHECKERBOARD
      is PatternSpec.Brick -> PatternKind.BRICK
    }

/**
 * The woods the pattern uses, each once, in role order: strips from first to last, the two
 * checkerboard woods, the brick then the mortar.
 */
fun PatternSpec.woodIds(): List<String> =
  when (this) {
    is PatternSpec.Stripes -> strips.map { it.speciesId }
    is PatternSpec.Checkerboard -> listOf(speciesA, speciesB)
    is PatternSpec.Brick -> listOf(brickSpecies, mortarSpecies)
  }.distinct()

/**
 * The pattern with [woods] set role by role, in the order [roleWoods] reports: a wood replaces
 * every strip of the role it takes the place of. A list shorter than the roles leaves the later
 * roles as they were; extra entries are ignored.
 */
fun PatternSpec.withWoods(woods: List<String>): PatternSpec =
  when (this) {
    is PatternSpec.Stripes -> {
      val roles = roleWoods()
      val replacement = roles.withIndex().associate { (i, id) -> id to (woods.getOrNull(i) ?: id) }
      copy(strips = strips.map { it.copy(speciesId = replacement.getValue(it.speciesId)) })
    }
    is PatternSpec.Checkerboard ->
      copy(speciesA = woods.getOrElse(0) { speciesA }, speciesB = woods.getOrElse(1) { speciesB })
    is PatternSpec.Brick ->
      copy(
        brickSpecies = woods.getOrElse(0) { brickSpecies },
        mortarSpecies = woods.getOrElse(1) { mortarSpecies },
      )
  }

/**
 * One wood per wood role of the pattern's build, in role order, repeats kept: the two checkerboard
 * woods, the brick then the mortar (which may be the same wood), and for stripes each species once
 * in strip order, as the stripes builder declares its roles.
 */
fun PatternSpec.roleWoods(): List<String> =
  when (this) {
    is PatternSpec.Stripes -> woodIds()
    is PatternSpec.Checkerboard -> listOf(speciesA, speciesB)
    is PatternSpec.Brick -> listOf(brickSpecies, mortarSpecies)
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
 * takes the first two, a brick takes the brick then the mortar.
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
  }
}

/**
 * Turns [from] into a pattern of kind [to], so that switching patterns keeps the user's woods.
 *
 * - Roles take [woodIds] of [from] in order and repeat it when it is shorter.
 * - The row height of an end-grain board, a checkerboard's cell and a brick's height are the same
 *   measurement, so they carry across each other. Every other size (strip widths, brick width,
 *   mortar) is the target's default.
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
  }
}

private fun rowSizeOf(pattern: PatternSpec): Length =
  when (pattern) {
    is PatternSpec.Stripes -> pattern.rowHeight
    is PatternSpec.Checkerboard -> pattern.targetCell
    is PatternSpec.Brick -> pattern.targetBrickHeight
  }
