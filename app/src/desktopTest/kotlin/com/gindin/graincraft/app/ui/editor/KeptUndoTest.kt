package com.gindin.graincraft.app.ui.editor

import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.design.BoardDesign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeptUndoTest {
  private val board = PreviewExamples.a.copy(name = "Second")
  private val woods = listOf(customWood("plum"))
  private val kept = KeptUndo()

  private fun named(name: String): BoardDesign = board.copy(name = name)

  private fun close() =
    kept.keep(board, woods, EditHistory().apply { edited(named("First"), "name") })

  @Test
  fun theSameBoardGetsItsStepsBack() {
    close()
    val saved = board.copy(revision = board.revision + 1)
    assertEquals("First", kept.take(saved, woods).undo(saved)?.name)
  }

  @Test
  fun aBoardChangedMeanwhileStartsAfresh() {
    close()
    assertFalse(kept.take(named("Theirs"), woods).canUndo)
  }

  /** An undone step could use the wood that has gone. */
  @Test
  fun otherCustomWoodsStartAfresh() {
    close()
    assertFalse(kept.take(board, emptyList()).canUndo)
  }

  @Test
  fun typingInTheSameFieldAgainIsAStepOfItsOwn() {
    close()
    val history = kept.take(board, woods)
    history.edited(board, "name")
    val third = named("Third")
    assertEquals("Second", history.undo(third)?.name)
    assertTrue(history.canUndo)
  }
}
