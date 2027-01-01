package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.core.stock.planCutListQuickly
import kotlinx.coroutines.channels.Channel

/**
 * A planner whose quick search settles nothing, and whose full search stays at each piece until the
 * test lets it [goOn]. Its plans are the real ones, except that they never use the piece [unused],
 * by which a test can tell them from another planner's.
 */
internal class HeldSearch(private val unused: String? = null) {
  /** How many full searches began. */
  var searches = 0
    private set

  private val steps = Channel<Unit>(Channel.UNLIMITED)

  val planner =
    LumberPlanner(
      quick = { parts, pieces, shop ->
        planCutListQuickly(parts, pieces, shop).copy(isBest = false)
      },
      full = { parts, pieces, shop, trying ->
        searches++
        for (piece in pieces) {
          trying(piece)
          steps.receive()
        }
        planWhileWanted(parts, pieces.filter { it.id != unused }, shop) {}
      },
    )

  /** Lets the search leave the next [pieces] it is at. */
  fun goOn(pieces: Int = 1) = repeat(pieces) { steps.trySend(Unit) }
}
