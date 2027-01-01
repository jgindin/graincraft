package com.gindin.graincraft.app.ui.rack

import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.core.stock.LabelledLeftovers
import com.gindin.graincraft.core.stock.Leftovers
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The Cut dialog's form as a board's plan fills it in. */
class CutFormTest {
  private val piece = PlanLumber.wal14
  private val end = piece.size.copy(length = inch(3))

  /** The keep-or-toss check alone would keep it, as it is thick enough for a face-grain board. */
  private val sliver = surfaced(inch(1, 5, 8), inch(0, 1, 8), inch(23))
  private val offcut = surfaced(inch(1, 5, 8), inch(2), inch(23))

  private fun labelled(vararg edges: Pair<PieceSize?, Int?>) =
    LabelledLeftovers(
      Leftovers(end, edges.map { it.first }),
      piece.label,
      edges.map { (_, n) -> n?.let(piece.label::child) },
    )

  @Test
  fun onlyWhatTheStepsLabelIsKeptInTheirOrder() {
    val form = CutForm(piece, labelled(sliver to null, offcut to 1, null to null, sliver to null))
    assertEquals(listOf(sliver, offcut, sliver), form.leftovers.map { it.form.size })
    assertEquals(listOf(false, true, false), form.leftovers.map { it.kept })
    assertEquals(RecordedCuts(end, listOf(offcut), stock = inch(2)), form.recorded())
  }

  /** The dialog doesn't make up a length for an end the plan doesn't have. */
  @Test
  fun anEndThatIsNotInThePlanHasNoLengthToSave() {
    val form =
      CutForm(piece, LabelledLeftovers(Leftovers(null, listOf(offcut)), null, listOf(null)))
    assertTrue(form.usedUp)
    assertTrue(form.canSave)
    form.usedUp = false
    assertEquals(Length.ZERO, form.marked.length)
    assertFalse(form.canSave)
    form.marked.length = inch(4)
    assertTrue(form.canSave)
  }

  /** Without a plan nothing is ticked off, and the piece is as it was. */
  @Test
  fun aCutWithoutAPlanStartsFromThePiece() {
    val form = CutForm(piece)
    assertFalse(form.usedUp)
    assertEquals(piece.size, form.marked.size)
    assertEquals(0, form.leftovers.size + form.strips.size)
    assertFalse(form.canSave)
  }
}
