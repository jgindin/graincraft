package com.jaygindin.graincraft.core.stock

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PieceLabelTest {
  private fun label(code: String, vararg n: Int) = PieceLabel(code, n.toList())

  @Test
  fun writtenWithASpaceAndDots() {
    assertEquals("WAL 14", label("WAL", 14).toString())
    assertEquals("WAL 4.1.1", label("WAL", 4, 1, 1).toString())
    assertEquals(label("WAL", 4, 1, 2), label("WAL", 4, 1).child(2))
  }

  @Test
  fun ordering() {
    val sorted =
      listOf(
        label("CHE", 1),
        label("CHE", 2),
        label("WAL", 1),
        label("WAL", 2),
        label("WAL", 3),
        label("WAL", 4),
        label("WAL", 4, 1),
        label("WAL", 4, 1, 1),
        label("WAL", 4, 2),
        label("WAL", 10),
      )
    assertEquals(sorted, sorted.reversed().sorted())
    assertTrue(label("WAL", 2) < label("WAL", 10))
    assertTrue(label("WAL", 14) < label("WAL", 14, 1))
  }
}
