package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.changeStrips
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.stripsFor
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Three devices apart. What one pair of them settled is not taken up again when the third joins, so
 * a board can lose a piece to one that then gives way itself. Nothing cut depends on it.
 */
class ThreeDevicesTest : BuildCombineBase() {
  private fun Rack.and(other: Rack) = combine(rackW, this, other)

  @Test
  fun aPieceLostToABoardThatThenGivesWayIsFree() {
    val a = rackW.started(first, "a", 10)
    val b = rackW.started(second, "b", 20)
    // The same design as a's, started earlier, and nothing in the rack held for it.
    val c = Rack(rackW.pieces).started(first, "c", 5).changeStrips("c", stripsFor(first))
    val late = a.and(b).and(c)
    assertEquals(listOf("c", "b"), late.builds.map { it.id })
    assertEquals(emptyMap(), late.claims())
    assertEquals(LostReason.CLAIMED_ELSEWHERE, late.lost("b", "wal14"))
    val early = a.and(c).and(b)
    assertEquals(mapOf("wal14" to "b", "wal9" to "b"), early.claims().ids())
    assertEquals(
      late.builds.map { it.strips to it.cuts },
      early.builds.map { it.strips to it.cuts },
    )
  }
}
