package com.gindin.graincraft.app.ui.editor

// Enough for an edit or two made while a slow disk writes the one before.
private const val CLOSING_WRITES = 5

/**
 * Writes every change before the editor closes, those made during a write included, and returns
 * whether it may close. It may not while a change is only in memory and a later write could save
 * it. A change that no write can save is given up, which a notice says, so that nobody is kept in
 * the editor for good.
 *
 * @param commitTyping takes the focus from the field being typed in, which gives up its text then.
 */
internal suspend fun EditorViewModel.finish(commitTyping: () -> Unit): Boolean {
  commitTyping()
  var writes = 0
  do {
    flush()
    commitTyping()
  } while (dirty && saveFailure == null && ++writes < CLOSING_WRITES)
  val failure = saveFailure
  return !dirty || (failure != null && givesUp(failure))
}

private fun EditorViewModel.givesUp(failure: Exception): Boolean {
  val lost = failure.isFinal() || state.value.deleted
  if (lost) store.notices.failed("save “${state.value.design.name}”", failure)
  return lost
}

/**
 * Whether the store refused the design itself: its file is from a newer app or holds another
 * design, or its id can't name a file. The disk's own failures are of other types, and can pass.
 */
private fun Exception.isFinal() = this is IllegalStateException || this is IllegalArgumentException
