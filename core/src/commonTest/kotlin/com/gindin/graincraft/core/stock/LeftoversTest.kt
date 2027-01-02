package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LeftoversTest {
  private val profile = ShopProfile()
  private val kerf = profile.kerf

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun surfaced(t: Length, w: Length, l: Length) = PlanExamples.surfaced(t, w, l)

  private fun leftoversOf(planned: PlannedPiece) =
    leftovers(planned.piece.size, planned.sections, profile)

  @Test
  fun exampleV() {
    val plan = planLumber(walnutOf(Examples.a), listOf(PlanExamples.wal14), profile)
    val left = leftoversOf(plan.pieces.single())
    assertEquals(PlanExamples.rough(Nominal.EIGHT_QUARTER, inch(6, 1, 4), inch(3, 3, 4)), left.end)
    assertEquals(
      listOf(
        surfaced(inch(1, 5, 8), inch(4, 5, 16), inch(23)),
        surfaced(inch(1, 9, 16), inch(1, 1, 8), inch(23)),
      ),
      left.edges,
    )
  }

  @Test
  fun exampleW() {
    val pieces = listOf(PlanExamples.wal14, PlanExamples.wal9)
    val plan = planLumber(walnutOf(Examples.a), pieces, profile)
    val (nine, fourteen) = plan.pieces.map { leftoversOf(it) }
    assertEquals(surfaced(inch(1, 3, 4), inch(1, 3, 4), inch(0, 7, 8)), nine.end)
    assertEquals(listOf(surfaced(inch(1, 5, 8), inch(0, 1, 16), inch(23))), nine.edges)
    assertEquals(
      PlanExamples.rough(Nominal.EIGHT_QUARTER, inch(6, 1, 4), inch(26, 7, 8)),
      fourteen.end,
    )
    assertEquals(listOf(surfaced(inch(1, 9, 16), inch(1, 1, 8), inch(23))), fourteen.edges)
  }

  /** Two sections of 20", each of two strips 2" wide. */
  private val sections =
    List(2) { s ->
      PlanSection(inch(20), List(2) { PlacedStrip(2 * s + it, inch(0, 3, 4), inch(2)) })
    }

  /** What is left of a piece this much bigger than the strips and the cuts between them. */
  private fun leftWithSpare(spare: Length) =
    leftovers(
      surfaced(inch(1), inch(4) + kerf + spare, inch(40) + kerf + spare),
      sections,
      profile,
    )

  @Test
  fun aPieceUsedToItsExactLengthAndWidthLeavesNothing() {
    val left = leftWithSpare(Length.ZERO)
    assertNull(left.end)
    assertEquals(listOf(null, null), left.edges)
  }

  @Test
  fun aSpareOfOneKerfIsAllSawdust() {
    val left = leftWithSpare(kerf)
    assertNull(left.end)
    assertEquals(listOf(null, null), left.edges)
  }

  @Test
  fun theSmallestPieceThereCanBeIsKept() {
    val smallest = inch(0, 1, 16)
    val left = leftWithSpare(kerf + smallest)
    assertEquals(surfaced(inch(1), inch(4) + kerf * 2 + smallest, smallest), left.end)
    assertEquals(List(2) { surfaced(inch(0, 3, 4), smallest, inch(20)) }, left.edges)
    val under = leftWithSpare(kerf + smallest - Length(1))
    assertNull(under.end)
    assertEquals(listOf(null, null), under.edges)
  }

  /** What is left beside a veneer strip is as thin as the strip once the section is planed. */
  @Test
  fun anOffcutThinnerThanAnyPieceIsNotKept() {
    fun edgeBeside(thickness: Length) =
      leftovers(
          surfaced(inch(1), inch(4), inch(40)),
          listOf(PlanSection(inch(20), listOf(PlacedStrip(0, thickness, inch(1))))),
          profile,
        )
        .edges
        .single()
    assertNull(edgeBeside(inch(0, 1, 16) - Length(1)))
    assertEquals(inch(2, 7, 8), edgeBeside(inch(0, 1, 16))?.width)
  }
}
