package com.jaygindin.graincraft.core.patterns

import kotlin.math.floor

// The chaotic pattern's random numbers. The algorithm and its constants are part of the design file
// format: a saved seed must give the same board on every platform and in every later version, so
// nothing here may change. Only Kotlin's own 64-bit Long arithmetic is used, which wraps the same
// way on the JVM and on Wasm.

private val GOLDEN_GAMMA = 0x9E3779B97F4A7C15uL.toLong()
private val MIX_1 = 0xBF58476D1CE4E5B9uL.toLong()
private val MIX_2 = 0x94D049BB133111EBuL.toLong()
private const val SHIFT_1 = 30
private const val SHIFT_2 = 27
private const val SHIFT_3 = 31

/** A double has 53 significant bits; the top 53 of a draw make one in [0, 1). */
private const val DOUBLE_BITS = 53
private const val DROPPED_BITS = Long.SIZE_BITS - DOUBLE_BITS
private const val DOUBLE_UNIT = 1.0 / (1L shl DOUBLE_BITS)

private val FNV_OFFSET = 0xCBF29CE484222325uL.toLong()
private const val FNV_PRIME = 0x100000001B3L

/** Vigna's SplitMix64: each draw adds the golden gamma to the state and mixes the result. */
class SplitMix64(seed: Long) {
  private var state = seed

  fun nextLong(): Long {
    state += GOLDEN_GAMMA
    var z = state
    z = (z xor (z ushr SHIFT_1)) * MIX_1
    z = (z xor (z ushr SHIFT_2)) * MIX_2
    return z xor (z ushr SHIFT_3)
  }

  /** In [0, 1): the draw's top 53 bits, scaled by 2⁻⁵³, which is exact. */
  fun nextDouble(): Double = (nextLong() ushr DROPPED_BITS).toDouble() * DOUBLE_UNIT

  /** From `lo` to `hi`, both included. */
  fun nextInt(lo: Int, hi: Int): Int = lo + floor(nextDouble() * (hi - lo + 1)).toInt()
}

/**
 * The seed of stream `index` of the stream family `name`: the FNV-1a 64 hash of the name's UTF-16
 * units, mixed with `seed` and with `index` times the golden gamma, then drawn once. Each strip and
 * each row has a stream of its own, so a board's existing strips and rows keep their draws when it
 * gains or loses some.
 */
fun streamSeed(seed: Long, name: String, index: Int): Long {
  var hash = FNV_OFFSET
  for (unit in name) hash = (hash xor unit.code.toLong()) * FNV_PRIME
  return SplitMix64(hash xor seed xor (index.toLong() * GOLDEN_GAMMA)).nextLong()
}
