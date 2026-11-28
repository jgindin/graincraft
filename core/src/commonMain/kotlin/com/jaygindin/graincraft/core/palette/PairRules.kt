package com.jaygindin.graincraft.core.palette

import com.jaygindin.graincraft.core.patterns.RoleKind
import kotlin.math.abs

/**
 * The hard rules on which woods may sit in which two roles of a pattern, given the boundary
 * [weights] the roles share. A pair of roles touches when it has any boundary at all, and is
 * significant when it has at least [SIGNIFICANT_WEIGHT] of it.
 */
internal class PairRules(
  private val pool: List<Wood>,
  private val kinds: List<RoleKind>,
  private val pinned: Set<Int>,
  weights: Map<Pair<Int, Int>, Double>,
) {
  private val n = kinds.size
  private val touch = Array(n) { BooleanArray(n) }

  /** Whether each pair of roles has enough boundary to count toward clarity. */
  val significant = Array(n) { BooleanArray(n) }

  init {
    val roles = 0 until n
    for ((pair, w) in weights.filter { (p, w) -> w > 0.0 && p.first != p.second }) {
      val (a, b) = pair
      if (a in roles && b in roles) {
        touch[a][b] = true
        touch[b][a] = true
        significant[a][b] = w >= SIGNIFICANT_WEIGHT
        significant[b][a] = w >= SIGNIFICANT_WEIGHT
      }
    }
  }

  /** Whether wood [w1] in role [r1] goes with wood [w2] in role [r2] under [tier]. */
  fun pairOk(r1: Int, w1: Int, r2: Int, w2: Int, tier: Tier): Boolean {
    val a = pool[w1]
    val b = pool[w2]
    return (tier.relaxPinnedPairs && r1 in pinned && r2 in pinned) ||
      (touchOk(r1, a, r2, b) &&
        (!significant[r1][r2] || lightnessGap(a.lab, b.lab) >= tier.minClarity) &&
        abs(a.species.jankaLbf - b.species.jankaLbf) <= MAX_JANKA_SPREAD &&
        cubesOrdered(r1, a, r2, b))
  }

  /**
   * Touching roles need different colours, and a bleeding wood may not be far beside a light one.
   */
  private fun touchOk(r1: Int, a: Wood, r2: Int, b: Wood): Boolean =
    !touch[r1][r2] || (a.id != b.id && a.lab != b.lab && !bleedsOnto(a, b) && !bleedsOnto(b, a))

  private fun bleedsOnto(bleeder: Wood, other: Wood): Boolean =
    bleeder.species.bleedsColor && other.lab.l - bleeder.lab.l > BLEED_LIGHTER_BY

  private fun cubesOrdered(r1: Int, a: Wood, r2: Int, b: Wood): Boolean {
    val k1 = cubeRank(kinds[r1])
    val k2 = cubeRank(kinds[r2])
    if (k1 < 0 || k2 < 0 || k1 == k2) return true
    val (lighter, darker) = if (k1 < k2) a to b else b to a
    return lighter.lab.l - darker.lab.l >= CUBE_STEP * abs(k2 - k1)
  }

  /** 0 for the lightest cube, then 1, 2; -1 for roles that are not cubes. */
  private fun cubeRank(kind: RoleKind): Int =
    when (kind) {
      RoleKind.LIGHTEST -> 0
      RoleKind.MIDDLE -> 1
      RoleKind.DARKEST -> 2
      else -> -1
    }
}
