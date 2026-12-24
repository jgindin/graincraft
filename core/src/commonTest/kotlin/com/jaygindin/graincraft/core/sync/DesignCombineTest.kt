package com.jaygindin.graincraft.core.sync

import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.EdgeTreatments
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.defaultPattern
import com.jaygindin.graincraft.core.sync.DesignState.Gone
import com.jaygindin.graincraft.core.sync.DesignState.Live
import com.jaygindin.graincraft.core.sync.DesignState.Trashed
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesignCombineTest {
  private fun board(name: String, revision: Long = 1) =
    BoardDesign(
      id = "a",
      name = name,
      revision = revision,
      updatedAtMillis = revision,
      grainMode = GrainMode.END_GRAIN,
      finished = Dimensions(Length.inches(16), Length.inches(12), Length.inches(1, 1, 2)),
      pattern = defaultPattern(PatternKind.STRIPES, listOf("hard-maple", "black-walnut")),
      edges = EdgeTreatments(),
    )

  private val v1 = board("One")
  private val v2 = board("Two")
  private val v3 = board("Three")

  private fun settled(state: DesignState) = DesignOutcome.Settled(state)

  private fun check(
    base: DesignState?,
    local: DesignState,
    remote: DesignState,
    expected: DesignOutcome,
  ) = assertEquals(expected, combineDesign(base, local, remote))

  @Test
  fun aChangeOnOneSideIsTaken() {
    check(Live(v1), Live(v1), Live(v2), settled(Live(v2)))
    check(Live(v1), Live(v2), Live(v1), settled(Live(v2)))
  }

  @Test
  fun changesOnBothSidesKeepBothBoards() {
    check(Live(v1), Live(v2), Live(v3), DesignOutcome.KeepBoth(Live(v3), Live(v2)))
    check(null, Live(v1), Live(v2), DesignOutcome.KeepBoth(Live(v2), Live(v1)))
  }

  @Test
  fun theSameBoardSavedTwiceIsNotAConflict() {
    check(Live(v1), Live(v2), Live(board("Two", 9)), settled(Live(board("Two", 9))))
  }

  @Test
  fun anEditedBoardOutlivesItsDeletion() {
    check(Live(v1), Trashed(v1), Live(v2), settled(Live(v2)))
    check(Live(v1), Live(v2), Trashed(v1), settled(Live(v2)))
    check(Live(v1), Live(v2), Gone, settled(Live(v2)))
  }

  @Test
  fun aDeletionAloneIsFollowed() {
    check(Live(v1), Live(v1), Trashed(v1), settled(Trashed(v1)))
    check(Live(v1), Trashed(v1), Live(v1), settled(Trashed(v1)))
  }

  @Test
  fun aBoardRemovedByHandGoesToTheTrash() {
    check(Live(v1), Live(v1), Gone, settled(Trashed(v1)))
    check(Live(v1), Gone, Live(v1), settled(Trashed(v1)))
  }

  @Test
  fun aRestoredBoardOutlivesAPurge() {
    check(Trashed(v1), Live(v1), Gone, settled(Live(v1)))
    check(Trashed(v1), Gone, Live(v1), settled(Live(v1)))
  }

  @Test
  fun aPurgeAloneIsFollowed() {
    check(Trashed(v1), Trashed(v1), Gone, settled(Gone))
    check(Trashed(v1), Gone, Trashed(v1), settled(Gone))
  }

  @Test
  fun boardsDeletedOnBothSidesKeepEveryEdit() {
    check(Live(v1), Trashed(v1), Trashed(v2), settled(Trashed(v2)))
    check(Live(v1), Trashed(v2), Trashed(v1), settled(Trashed(v2)))
    check(Live(v1), Trashed(v2), Trashed(v3), DesignOutcome.KeepBoth(Trashed(v3), Trashed(v2)))
  }

  @Test
  fun aBoardEditedAndThenDeletedStaysInTheTrash() {
    check(Live(v1), Trashed(v2), Live(v3), DesignOutcome.KeepBoth(Live(v3), Trashed(v2)))
    check(Live(v1), Live(v3), Trashed(v2), DesignOutcome.KeepBoth(Live(v3), Trashed(v2)))
    check(null, Live(v1), Trashed(v1), settled(Live(v1)))
  }

  @Test
  fun aRestoredBoardStaysWhateverTheOtherSideDidWithIt() {
    // Restored, edited and deleted again on one side, only restored on the other.
    check(Trashed(v1), Trashed(v2), Live(v1), DesignOutcome.KeepBoth(Live(v1), Trashed(v2)))
    // Restored on both sides, and edited on one.
    check(Trashed(v1), Live(v2), Live(v1), settled(Live(v2)))
    check(Trashed(v1), Live(v1), Live(v2), settled(Live(v2)))
  }

  @Test
  fun aBoardOnOneSideOnlyIsNew() {
    check(null, Live(v1), Gone, settled(Live(v1)))
    check(null, Gone, Trashed(v1), settled(Trashed(v1)))
  }

  @Test
  fun sameBoardIgnoresOnlyTheSaveCounters() {
    assertTrue(v1.sameBoard(board("One", 5)))
    assertFalse(v1.sameBoard(v2))
  }

  @Test
  fun aCopyIsNamedForItsDeviceOnce() {
    assertEquals("Walnut (from Laptop)", copyName("Walnut", "Laptop"))
    assertEquals("Walnut (from Laptop)", copyName("Walnut (from Laptop)", "Laptop"))
    assertEquals("Walnut (from Laptop) (from Phone)", copyName("Walnut (from Laptop)", "Phone"))
  }
}
