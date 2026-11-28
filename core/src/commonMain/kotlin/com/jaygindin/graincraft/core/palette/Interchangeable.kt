package com.jaygindin.graincraft.core.palette

import com.jaygindin.graincraft.core.patterns.RoleKind
import kotlin.math.abs

/** Two shares of boundary this close are the same. */
private const val SAME_WEIGHT = 1e-9

/**
 * The free roles of a pattern that can swap woods without changing the board: those of one kind
 * that share the same boundary with every other role (a checkerboard's two woods). [ids] are the
 * wood ids of the pool, by index.
 */
internal class Interchangeable(
  private val kinds: List<RoleKind>,
  private val pinned: Set<Int>,
  private val weights: Map<Pair<Int, Int>, Double>,
  private val ids: List<String>,
) {
  private val n = kinds.size

  private val groups: List<List<Int>> =
    (0 until n)
      .filter { it !in pinned }
      .groupBy { r -> (0 until n).filter { it !in pinned && same(r, it) }.min() }
      .values
      .filter { it.size > 1 }

  /** [woods] with the woods of each group of roles put in id order. */
  fun canonical(woods: IntArray): List<Int> {
    val out = woods.toMutableList()
    for (group in groups) {
      val sorted = group.map { woods[it] }.sortedBy { ids[it] }
      group.forEachIndexed { i, role -> out[role] = sorted[i] }
    }
    return out
  }

  private fun same(a: Int, b: Int): Boolean =
    kinds[a] == kinds[b] &&
      (0 until n).all { k -> k == a || k == b || abs(weight(a, k) - weight(b, k)) < SAME_WEIGHT }

  private fun weight(a: Int, b: Int): Double = weights[minOf(a, b) to maxOf(a, b)] ?: 0.0
}
