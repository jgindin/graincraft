package com.jaygindin.graincraft.core.patterns

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The chaotic pattern's generator is part of the design file format: these values are pinned, and
 * the tests run on the JVM and on Wasm, so a seed gives the same board everywhere.
 */
class SplitMix64Test {
  @Test
  fun referenceValue() {
    val g = SplitMix64(0)
    // The published SplitMix64 sequence for seed 0 starts e220a8397b1dcdaf, 6e789e6aa1b965f4.
    assertEquals(0xE220A8397B1DCDAFuL.toLong(), g.nextLong())
    assertEquals(-2152535657050944081L, SplitMix64(0).nextLong())
    assertEquals(0x6E789E6AA1B965F4L, g.nextLong())
  }

  @Test
  fun sameSeedSameOutputOnEveryPlatform() {
    // Computed independently with arbitrary-precision arithmetic reduced mod 2^64.
    val g = SplitMix64(42)
    assertEquals(-4767286540954276203L, g.nextLong())
    assertEquals(2949826092126892291L, g.nextLong())
    assertEquals(0.27860113025513866, g.nextDouble())
    assertEquals(-5, g.nextInt(-16, 16))
    assertEquals(0, g.nextInt(0, 2))
    assertEquals(-1956407806741107680L, SplitMix64(-1).nextLong())
    assertEquals(5196802822362493915L, SplitMix64(Long.MIN_VALUE).nextLong())
  }

  @Test
  fun streamSeedsArePinned() {
    assertEquals(-4557867534353903507L, streamSeed(42, "strip", 0))
    assertEquals(3708614663031282492L, streamSeed(42, "row", 3))
    assertEquals(-6520079155521978515L, streamSeed(-1, "row", 0))
    assertEquals(-5649267739215991380L, streamSeed(0, "strip", Int.MAX_VALUE))
  }

  @Test
  fun streamsDifferByNameIndexAndSeed() {
    val seeds =
      listOf(
        streamSeed(7, "strip", 0),
        streamSeed(7, "strip", 1),
        streamSeed(7, "row", 0),
        streamSeed(8, "strip", 0),
      )
    assertEquals(seeds.size, seeds.toSet().size)
  }

  @Test
  fun doublesAreInTheUnitIntervalAndIntsInclusive() {
    val g = SplitMix64(123)
    val ints = List(2000) { g.nextInt(-3, 3) }
    assertEquals((-3..3).toSet(), ints.toSet())
    repeat(2000) {
      val d = g.nextDouble()
      assertTrue(d >= 0.0 && d < 1.0, "$d")
    }
    assertEquals(List(5) { 4 }, List(5) { g.nextInt(4, 4) })
  }
}
