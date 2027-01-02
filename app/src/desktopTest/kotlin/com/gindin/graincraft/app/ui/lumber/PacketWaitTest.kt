package com.gindin.graincraft.app.ui.lumber

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PacketWaitTest {
  private val wait = PacketWait()

  private fun TestScope.after(millis: Long) {
    testScheduler.advanceTimeBy(millis)
    runCurrent()
  }

  @Test
  fun onlyAWaitOfAThirdOfASecondIsLong() = runTest {
    val packet = async {
      wait.during { made ->
        delay(1_000)
        made()
        // The save dialog, which has nothing to wait for.
        delay(1_000)
        "packet"
      }
    }
    after(332)
    assertFalse(wait.isLong)
    after(1)
    assertTrue(wait.isLong)
    after(1_000 - 334)
    assertTrue(wait.isLong)
    after(1)
    assertFalse(wait.isLong)
    after(900)
    assertFalse(wait.isLong)
    assertEquals("packet", packet.await())
  }

  @Test
  fun aPacketThatIsThereAtOnceIsNeverWaitedFor() = runTest {
    launch {
      wait.during { made ->
        made()
        delay(1_000)
      }
    }
    after(999)
    assertFalse(wait.isLong)
  }

  @Test
  fun aWaitThatFailsOrIsGivenUpIsOver() = runTest {
    assertFailsWith<IllegalStateException> {
      wait.during {
        delay(500)
        check(!wait.isLong) { "no packet" }
      }
    }
    assertFalse(wait.isLong)

    val left = launch { wait.during { delay(5_000) } }
    after(500)
    assertTrue(wait.isLong)
    left.cancel()
    runCurrent()
    assertFalse(wait.isLong)
  }
}
