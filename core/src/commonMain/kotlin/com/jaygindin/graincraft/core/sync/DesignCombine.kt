package com.jaygindin.graincraft.core.sync

import com.jaygindin.graincraft.core.design.BoardDesign

/** Where a design is on one side: in the library, in the trash, or nowhere. */
sealed interface DesignState {
  data class Live(val design: BoardDesign) : DesignState

  data class Trashed(val design: BoardDesign) : DesignState

  data object Gone : DesignState
}

sealed interface DesignOutcome {
  /** Both sides end in [state]. */
  data class Settled(val state: DesignState) : DesignOutcome

  /** [remote] keeps the id; [mine], this device's version, becomes a design of its own. */
  data class KeepBoth(val remote: DesignState, val mine: DesignState) : DesignOutcome
}

/**
 * What becomes of one design, given the state both sides last agreed on ([base], null when there is
 * none). Two different boards are both kept, and a board in the library outlives a deletion unless
 * the deletion is the only change.
 */
fun combineDesign(
  base: DesignState?,
  local: DesignState,
  remote: DesignState,
): DesignOutcome =
  when {
    local sameAs remote -> DesignOutcome.Settled(remote)
    base != null && local sameAs base -> DesignOutcome.Settled(follow(base, remote))
    base != null && remote sameAs base -> DesignOutcome.Settled(follow(base, local))
    else -> bothChanged(base, local, remote)
  }

/** Takes the only [change]; a library board that vanished was removed by hand, so it is trashed. */
private fun follow(base: DesignState, change: DesignState): DesignState =
  if (base is DesignState.Live && change == DesignState.Gone) DesignState.Trashed(base.design)
  else change

private fun bothChanged(
  base: DesignState?,
  local: DesignState,
  remote: DesignState,
): DesignOutcome {
  val sameKind = local::class == remote::class
  val agreed = base?.design
  return when {
    // Both in the trash, and one of them never edited: the edited one holds everything.
    sameKind && agreed != null && local.design?.sameBoard(agreed) == true ->
      DesignOutcome.Settled(remote)
    sameKind && agreed != null && remote.design?.sameBoard(agreed) == true ->
      DesignOutcome.Settled(local)
    sameKind -> DesignOutcome.KeepBoth(remote, local)
    else -> DesignOutcome.Settled(maxOf(local, remote, compareBy { it.rank }))
  }
}

private val DesignState.design: BoardDesign?
  get() =
    when (this) {
      is DesignState.Live -> design
      is DesignState.Trashed -> design
      DesignState.Gone -> null
    }

/** How much of the design is left: the library beats the trash, which beats nothing. */
private val DesignState.rank: Int
  get() =
    when (this) {
      is DesignState.Live -> 2
      is DesignState.Trashed -> 1
      DesignState.Gone -> 0
    }

private infix fun DesignState.sameAs(other: DesignState): Boolean {
  val mine = design
  val theirs = other.design
  return this::class == other::class && (mine == theirs || mine?.sameBoard(theirs) == true)
}

/** True when the boards are the same whatever their save counters say. */
fun BoardDesign.sameBoard(other: BoardDesign?): Boolean =
  other != null && copy(revision = other.revision, updatedAtMillis = other.updatedAtMillis) == other

/** The name of this device's copy, such as "Walnut end grain (from Laptop)". */
fun copyName(name: String, device: String): String {
  val suffix = " (from $device)"
  return if (name.endsWith(suffix)) name else name + suffix
}
