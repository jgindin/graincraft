package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.CutListPlan
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.planStrips
import com.gindin.graincraft.core.stock.planStripsQuickly
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** More boards than anyone goes back and forth between. */
private const val MOST_REMEMBERED = 50

/**
 * Plans boards' strips for the whole app, so that the Lumber tab, build guide, packet, library and
 * wood suggestions show the same plan of a board. A finished plan is remembered while the app runs,
 * by all that it is made from, and two who want the same one share a search. It plans where it is
 * called, which must be off the main thread, and stops when its callers are cancelled.
 *
 * @param quick plans without the longer search.
 * @param full plans with it, telling of each piece it tries; tests hold it up and count it.
 */
class LumberPlanner(
  private val quick: suspend (List<StripNeed>, List<StockPiece>, ShopProfile) -> CutListPlan =
    ::planQuicklyWhileWanted,
  private val full:
    suspend (List<StripNeed>, List<StockPiece>, ShopProfile, (StockPiece) -> Unit) -> CutListPlan =
    ::planWhileWanted,
) {
  private data class Inputs(
    val strips: List<StripNeed>,
    val pieces: List<StockPiece>,
    val profile: ShopProfile,
  )

  /** A search under way, which one caller makes while the others wait for [working]. */
  private class Search {
    val working = Mutex()
    val followers = MutableStateFlow(emptyList<(StockPiece) -> Unit>())
    var callers = 0
  }

  private val lock = Mutex()
  private val finished = LinkedHashMap<Inputs, CutListPlan>()
  private val searches = HashMap<Inputs, Search>()

  /**
   * The plan as far as the quick search gets, or the finished one when it is known. Only what
   * [CutListPlan.isSettled] says holds for the finished one too.
   */
  suspend fun quickPlan(
    strips: List<StripNeed>,
    pieces: List<StockPiece>,
    profile: ShopProfile,
  ): CutListPlan {
    val inputs = Inputs(strips, pieces, profile)
    return known(inputs)
      ?: quick(strips, pieces, profile).also { if (it.isBest) remember(inputs, it) }
  }

  /**
   * The finished plan, which every screen shows. [trying] hears of each piece as it is tried, also
   * when another caller's search is the one that tries it.
   */
  suspend fun plan(
    strips: List<StripNeed>,
    pieces: List<StockPiece>,
    profile: ShopProfile,
    trying: (StockPiece) -> Unit = {},
  ): CutListPlan {
    val inputs = Inputs(strips, pieces, profile)
    val search = lock.withLock { searches.getOrPut(inputs, ::Search).also { it.callers++ } }
    search.followers.update { it + trying }
    try {
      return search.working.withLock {
        known(inputs)
          ?: full(strips, pieces, profile) { piece -> search.followers.value.forEach { it(piece) } }
            .also { remember(inputs, it) }
      }
    } finally {
      search.followers.update { it - trying }
      withContext(NonCancellable) {
        lock.withLock { if (--search.callers == 0) searches -= inputs }
      }
    }
  }

  private suspend fun known(inputs: Inputs): CutListPlan? = lock.withLock {
    // Put back at the end, as the first is the one to forget.
    finished.remove(inputs)?.also { finished[inputs] = it }
  }

  private suspend fun remember(inputs: Inputs, plan: CutListPlan) = lock.withLock {
    finished[inputs] = plan
    if (finished.size > MOST_REMEMBERED) finished.remove(finished.keys.first())
  }
}

/**
 * [planStrips] for as long as the caller isn't cancelled: a board of many different strips takes a
 * while to plan from a large rack.
 */
internal suspend fun planWhileWanted(
  strips: List<StripNeed>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
  trying: (StockPiece) -> Unit,
): CutListPlan {
  val context = currentCoroutineContext()
  return planStrips(strips, pieces, profile, trying) { context.ensureActive() }
}

/** [planStripsQuickly] for as long as the caller isn't cancelled. */
internal suspend fun planQuicklyWhileWanted(
  strips: List<StripNeed>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
): CutListPlan {
  val context = currentCoroutineContext()
  return planStripsQuickly(strips, pieces, profile) { context.ensureActive() }
}
