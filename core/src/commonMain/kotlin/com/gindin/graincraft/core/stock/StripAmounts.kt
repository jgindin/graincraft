package com.gindin.graincraft.core.stock

/** What makes two strips alike: all that matters for where they can go. */
internal fun sizeOf(s: StripNeed) =
  s.copy(id = 0, panelNames = emptyList(), laminated = false, bevel = null)

/** How many numbers [Amounts] would have for [strips], or more than an `Int` when that is more. */
internal fun amountsOf(strips: List<StripNeed>): Long =
  strips.groupingBy(::sizeOf).eachCount().values.fold(1L) { all, count ->
    minOf(all * (count + 1), Int.MAX_VALUE + 1L)
  }

/** Strips of one size. */
internal class Kind(val strips: List<StripNeed>) {
  val strip = strips.first()

  /** The narrowest rip first, as it uses up the least wood. */
  val ways = strip.ways().distinct().sortedBy { it.rip }
}

/**
 * How many of each kind of strip: every such amount up to all of them has a number, from 0 for none
 * to [size] less one for all. Numbers add up as the amounts do.
 */
internal class Amounts(strips: List<StripNeed>) {
  /** In the order of the strips, so the longest first. */
  val kinds: List<Kind> = strips.groupBy(::sizeOf).values.map(::Kind)
  val strips = strips.size

  /** What one strip of each kind adds to an amount's number. */
  private val ones: List<Int> = kinds.runningFold(1) { one, kind -> one * (kind.strips.size + 1) }
  val size = ones.last()

  private val each: List<IntArray> =
    List(size) { amount ->
      IntArray(kinds.size) { k -> amount / ones[k] % (kinds[k].strips.size + 1) }
    }
  private val counts = IntArray(size) { each[it].sum() }

  /** Where each kind's count starts in [packed]. Each has a bit to spare above it. */
  private val starts: List<Int> =
    kinds.runningFold(0) { at, kind ->
      at + Int.SIZE_BITS - kind.strips.size.countLeadingZeroBits() + 1
    }
  private val spare = starts.drop(1).fold(0L) { bits, next -> bits or (1L shl (next - 1)) }

  /** All of an amount's counts in one number, as [has] is asked more than anything else. */
  private val packed =
    LongArray(size) { amount ->
      kinds.indices.fold(0L) { bits, k -> bits or (each[amount][k].toLong() shl starts[k]) }
    }

  fun count(amount: Int) = counts[amount]

  fun numberOf(kind: Int, count: Int) = ones[kind] * count

  /** How many of a kind there are in an amount. */
  fun of(amount: Int, kind: Int) = each[amount][kind]

  /** Whether [all] has all that [some] has. */
  fun has(all: Int, some: Int): Boolean = (packed[all] or spare) - packed[some] and spare == spare

  /** The first kind of which there is any, which is the longest. */
  fun longest(amount: Int) = each[amount].indexOfFirst { it > 0 }

  /** For each amount, what [one] gives for every strip in it, added up. */
  fun total(one: (Kind) -> Volume): List<Volume> {
    val perStrip = kinds.map(one)
    val totals = ArrayList<Volume>(size)
    totals += Volume.ZERO
    for (amount in 1 until size) {
      val k = longest(amount)
      totals += totals[amount - ones[k]] + perStrip[k]
    }
    return totals
  }
}
