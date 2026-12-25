package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.core.design.BoardDesign

private const val HISTORY_STEPS = 100

/** The open design's undo and redo steps. */
internal class EditHistory {
  private val undoStack = ArrayDeque<BoardDesign>()
  private val redoStack = ArrayDeque<BoardDesign>()

  // The coalescing key of the last edit, while further edits with it join the same undo step.
  private var runKey: String? = null

  val canUndo: Boolean
    get() = undoStack.isNotEmpty()

  val canRedo: Boolean
    get() = redoStack.isNotEmpty()

  /** Records an edit of [current], as part of the last step when [key] continues it. */
  fun edited(current: BoardDesign, key: String?) {
    val continuing = key != null && key == runKey && canUndo
    runKey = key
    if (!continuing) {
      undoStack.addLast(current)
      if (undoStack.size > HISTORY_STEPS) undoStack.removeFirst()
    }
    redoStack.clear()
  }

  /** The design to go back to from [current], or null when there is none. */
  fun undo(current: BoardDesign): BoardDesign? = step(undoStack, redoStack, current)

  fun redo(current: BoardDesign): BoardDesign? = step(redoStack, undoStack, current)

  private fun step(
    from: ArrayDeque<BoardDesign>,
    to: ArrayDeque<BoardDesign>,
    current: BoardDesign,
  ): BoardDesign? {
    runKey = null
    val next = from.removeLastOrNull() ?: return null
    to.addLast(current)
    return restore(next, current)
  }

  /** The board goes by another name now, in every step that had the old one. */
  fun rename(from: String, to: String) {
    for (stack in listOf(undoStack, redoStack)) {
      for (i in stack.indices) if (stack[i].name == from) stack[i] = stack[i].copy(name = to)
    }
  }

  fun clear() {
    undoStack.clear()
    redoStack.clear()
    runKey = null
  }
}

/**
 * A design from the history, as a version of the [current] board: with its id, its revision so that
 * saves never count back, and every embedded wood either knows in case the user has since deleted
 * one.
 */
private fun restore(from: BoardDesign, current: BoardDesign): BoardDesign =
  from.copy(
    id = current.id,
    revision = current.revision,
    updatedAtMillis = current.updatedAtMillis,
    embeddedCustomWoods =
      (current.embeddedCustomWoods + from.embeddedCustomWoods).distinctBy { it.id },
  )
