package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.sum

/**
 * Finds the split [splitPanel] describes without trying every one, which a panel of hundreds of
 * narrow strips in many sub-panels would make far too slow. With the fewest groups fixed, the
 * smallest widest group is the least width the greedy split still fits in that many groups; the
 * widest narrowest group is the most that still leaves a split with every group between the two;
 * and the leftmost boundaries are then taken one at a time, each as far left as leaves the rest
 * splittable. Strip widths are positive, so the strips a group can end at form a run.
 */
private class Splitter(private val widths: List<Length>, private val limit: Length) {
  private val n = widths.size

  /** `prefix[i]` is the width of the first `i` strips. */
  private val prefix = LongArray(n + 1)

  init {
    widths.forEachIndexed { i, w -> prefix[i + 1] = prefix[i] + w.nanometres }
  }

  fun solve(): List<IntRange> {
    val groups = fewest(limit.nanometres)
    // No group is narrower than its widest strip, which keeps the greedy split moving.
    val strip = widths.maxOf { it.nanometres }
    val widest = least(strip, limit.nanometres) { fewest(it) <= groups }
    val narrowest = most(0L, widest) { finishing(it, widest, groups)[groups][0] }
    return leftmost(narrowest, widest, groups)
  }

  /** The fewest groups no wider than [max], each taking as many strips as fit. */
  private fun fewest(max: Long): Int {
    var count = 0
    var start = 0
    while (start < n) {
      var end = start
      while (end < n && prefix[end + 1] - prefix[start] <= max) end++
      count++
      start = end
    }
    return count
  }

  /**
   * `result[g][i]`: whether strips `i` until the end split into `g` groups, each from [min] to
   * [max] wide.
   */
  private fun finishing(min: Long, max: Long, groups: Int): Array<BooleanArray> {
    val can = Array(groups + 1) { BooleanArray(n + 1) }
    can[0][n] = true
    for (g in 1..groups) {
      // counts[j] is how many of can[g − 1][j..n] are true, so a run is checked at once.
      val counts = IntArray(n + 2)
      for (j in n downTo 0) counts[j] = counts[j + 1] + if (can[g - 1][j]) 1 else 0
      var lo = 0
      var hi = 0
      for (i in 0..n) {
        // The ends j > i with min <= prefix[j] − prefix[i] <= max are lo until hi.
        if (lo < i + 1) lo = i + 1
        while (lo <= n && prefix[lo] - prefix[i] < min) lo++
        if (hi < lo) hi = lo
        while (hi <= n && prefix[hi] - prefix[i] <= max) hi++
        can[g][i] = lo < hi && counts[lo] - counts[hi] > 0
      }
    }
    return can
  }

  private fun leftmost(min: Long, max: Long, groups: Int): List<IntRange> {
    val can = finishing(min, max, groups)
    val result = mutableListOf<IntRange>()
    var start = 0
    for (left in groups downTo 1) {
      val end =
        (start + 1..n).first { j ->
          val width = prefix[j] - prefix[start]
          width in min..max && can[left - 1][j]
        }
      result += start until end
      start = end
    }
    return result
  }
}

/** The least value from [low] to [high] that [fits], which fits from some value on. */
private fun least(low: Long, high: Long, fits: (Long) -> Boolean): Long {
  var lo = low
  var hi = high
  while (lo < hi) {
    val mid = lo + (hi - lo) / 2
    if (fits(mid)) hi = mid else lo = mid + 1
  }
  return lo
}

/** The most value from [low] to [high] that [fits], which fits up to some value. */
private fun most(low: Long, high: Long, fits: (Long) -> Boolean): Long {
  var lo = low
  var hi = high
  while (lo < hi) {
    val mid = lo + (hi - lo + 1) / 2
    if (fits(mid)) lo = mid else hi = mid - 1
  }
  return lo
}

/**
 * Splits strips into contiguous groups no wider than `limit`. Picks the fewest groups, then the
 * smallest widest group, then the widest narrowest group, then the leftmost boundaries (compared in
 * order). Null when a single strip exceeds the limit; a null limit gives one group.
 *
 * Every group is `edge` wider than its strips: pieces that meet along a zigzag rather than a
 * straight line, such as a tumbling cubes band's periods, overhang the strips' widths at the
 * group's ends. The same `edge` widens every group, so the choice is the one for strips under
 * `limit − edge`.
 */
fun splitPanel(
  stripWidths: List<Length>,
  limit: Length?,
  edge: Length = Length.ZERO,
): List<IntRange>? {
  val within = limit?.let { it - edge }
  return when {
    stripWidths.isEmpty() -> emptyList()
    within == null || stripWidths.sum() <= within -> listOf(stripWidths.indices)
    stripWidths.any { it > within } -> null
    else -> Splitter(stripWidths, within).solve()
  }
}

/** `ceil(width / limit)` equal parts that sum to `width`; the first parts take the leftover. */
fun splitEvenly(width: Length, limit: Length?): List<Length> {
  if (limit == null || width <= limit) return listOf(width)
  return splitEvenly(width, ((width.nanometres + limit.nanometres - 1) / limit.nanometres).toInt())
}

/** `n` parts that sum to `total` exactly; the first parts take the extra nanometres. */
fun splitEvenly(total: Length, n: Int): List<Length> {
  val base = total.nanometres.floorDiv(n.toLong())
  val extra = (total.nanometres - base * n).toInt()
  return List(n) { i -> Length(if (i < extra) base + 1 else base) }
}

/** `("1", 2)` gives `1A`, `1B`; a single part keeps the bare name. */
fun subPanelNames(base: String, count: Int): List<String> =
  if (count == 1) listOf(base) else List(count) { i -> base + ('A' + i) }
