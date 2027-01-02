package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.StockPiece
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * A plan that is ready sooner than this, in milliseconds, comes without a word of planning it, and
 * until then the board's plan from before the change stays on screen.
 */
internal const val SAID_AFTER = 333L

/** How long the name of a piece being tried shows at least, in milliseconds, to be read. */
private const val EACH_NAMED_FOR = 400L

/**
 * Does [work], which tells of each piece as it tries it, and once it has taken a while has [say]
 * name the piece, or null while none is known. What is being tried changes far faster than it can
 * be read, so it is looked at now and then. Each name is that of the piece tried just then.
 */
internal suspend fun <T> sayingWhatIsTried(
  say: suspend (PieceLabel?) -> Unit,
  work: suspend (trying: (StockPiece) -> Unit) -> T,
): T = coroutineScope {
  val trying = MutableStateFlow<StockPiece?>(null)
  val telling = launch {
    delay(SAID_AFTER)
    if (trying.value == null) say(null)
    while (true) {
      say(trying.filterNotNull().first().label)
      delay(EACH_NAMED_FOR)
    }
  }
  val done = work { trying.value = it }
  // Joined, so that nothing is said of planning once the plan is there.
  telling.cancelAndJoin()
  done
}
