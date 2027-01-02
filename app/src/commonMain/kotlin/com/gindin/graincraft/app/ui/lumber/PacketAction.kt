package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * What a button that exports or prints the packet does, and whether it is [isWaiting] for the
 * packet, which it shows in place of its icon.
 */
@Stable
class PacketAction internal constructor(private val wait: PacketWait, val start: () -> Unit) {
  val isWaiting: Boolean
    get() = wait.isLong
}

/** The wait for a packet, whose board may take seconds to plan. */
@Stable
internal class PacketWait {
  /** As with the plan itself, a packet that is ready sooner comes without a word. */
  var isLong by mutableStateOf(false)
    private set

  /**
   * Does [work], which calls `made` once it has the packet: while a dialog or the print screen is
   * up there is nothing to wait for.
   */
  suspend fun <T> during(work: suspend (made: () -> Unit) -> T): T = coroutineScope {
    val telling = launch {
      delay(SAID_AFTER)
      isLong = true
    }
    val made = {
      telling.cancel()
      isLong = false
    }
    try {
      work(made)
    } finally {
      made()
    }
  }
}
