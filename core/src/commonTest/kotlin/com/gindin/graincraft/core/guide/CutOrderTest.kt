package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PlacedStrip
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.PlanSection
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.leftovers
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.LengthUnit
import com.gindin.graincraft.core.units.UnitFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Shortened or not, a longer part of a board is drawn longer than a shorter one. */
internal class CutOrderTest : CutPieces() {
  private val metric = UnitFormatter(LengthUnit.MILLIMETRE, FractionPrecision.SIXTEENTH)

  /** A 5-1/2" wide board cut into sections of [lengths], with [left] left over. */
  private fun board(lengths: List<Length>, left: Length): LumberPlan {
    val strips = lengths.mapIndexed { i, l -> strip(i, inch(0, 3, 4), inch(2), l) }
    val sections = strips.map {
      PlanSection(it.length, listOf(PlacedStrip(it.id, it.width, it.height)))
    }
    val whole = lengths.fold(left) { sum, l -> sum + l + profile.kerf }
    val piece = maple(inch(0, 3, 4), inch(5, 1, 2), whole)
    return LumberPlan(strips, listOf(PlannedPiece(piece, sections)), emptyList())
  }

  private fun assertInOrder(plan: LumberPlan, f: UnitFormatter) {
    for (planned in plan.pieces) {
      val end = leftovers(planned.piece.size, planned.sections, profile).end?.length
      val lengths = planned.sections.map { it.length } + listOfNotNull(end)
      val diagram = cuttingDiagram(planned, plan.strips, woods, profile, f)
      val sizes = diagram.elements.filterIsInstance<DiagramElement.Dimension>().dropLast(2)
      assertEquals(lengths.size, sizes.size)
      val parts = lengths.zip(sizes.map { it.x2 - it.x1 }).sortedBy { it.first }
      for ((shorter, longer) in parts.zipWithNext()) {
        val ordered =
          if (shorter.first == longer.first) longer.second == shorter.second.near(longer.second)
          else longer.second > shorter.second
        assertTrue(ordered, "${parts.map { (l, drawn) -> "${f.format(l)} at $drawn" }}")
      }
    }
  }

  /** [other] when the two differ only by how sums are rounded. */
  private fun Double.near(other: Double) = if (kotlin.math.abs(this - other) < 1e-9) other else this

  @Test fun fourSectionsOf23AndAnEndOf3() = assertInOrder(board(List(4) { inch(23) }, inch(3)), fmt)

  @Test
  fun fourSectionsOf23AndAnEndOf5AndAHalf() =
    assertInOrder(board(List(4) { inch(23) }, inch(5, 1, 2)), fmt)

  @Test
  fun fourSectionsOf23AndAnEndOf5And15Sixteenths() =
    assertInOrder(board(List(4) { inch(23) }, inch(5, 15, 16)), fmt)

  @Test
  fun fourSectionsOf7AndAnEndOf5AndAHalf() =
    assertInOrder(board(List(4) { inch(7) }, inch(5, 1, 2)), fmt)

  @Test
  fun fourSectionsOf23AndAnEndOf127Millimetres() =
    assertInOrder(board(List(4) { inch(23) }, inch(5)), metric)

  @Test
  fun theOwnersBoardsAndTheExamples() {
    val x = plan(List(2) { strip(it, inch(0, 3, 4), inch(1, 5, 16), inch(18)) }, PlanExamples.map3)
    for (plan in listOf(PlanExamples.che3, PlanExamples.wal8, PlanExamples.wideMap3, v, w, x)) {
      assertTrue(plan.pieces.isNotEmpty())
      assertInOrder(plan, fmt)
      assertInOrder(plan, metric)
    }
  }

  @Test
  fun anySectionsAndEnd() {
    val lengths = (7..48).map { inch(it) }
    val ends = (4..120).map { inch(0, it, 4) } + inch(5, 15, 16)
    for (f in listOf(fmt, metric)) {
      for (count in 1..5) {
        for (length in lengths) {
          for (end in ends) assertInOrder(board(List(count) { length }, end), f)
        }
      }
    }
  }

  /** The end comes between the sections in length as well as under and over them all. */
  @Test
  fun sectionsOfTwoLengths() {
    val lengths = listOf(2, 4, 7, 12, 23, 48).map { inch(it) }
    for (first in lengths) {
      for (second in lengths) {
        for (count in 1..4) {
          for (end in 1..30) {
            assertInOrder(board(listOf(first) + List(count) { second }, inch(end)), fmt)
          }
        }
      }
    }
  }
}
