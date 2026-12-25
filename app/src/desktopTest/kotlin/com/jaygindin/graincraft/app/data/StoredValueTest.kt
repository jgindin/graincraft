package com.jaygindin.graincraft.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val DISK_MILLIS = 100L

/** A text of comma-separated words, where combining two changes keeps the words of both. */
@OptIn(ExperimentalCoroutinesApi::class)
class StoredValueTest {
  private var disk = "disk"
  private val outside = MutableStateFlow(0)
  private val saves = mutableListOf<Pair<String, String>>()

  private suspend fun save(value: String, basedOn: String): String {
    saves += value to basedOn
    delay(DISK_MILLIS)
    val added = disk.split(",") - basedOn.split(",").toSet()
    disk = if (disk == basedOn) value else (value.split(",") + added).distinct().joinToString(",")
    return disk
  }

  private fun TestScope.stored() =
    StoredValue(
      "none",
      backgroundScope,
      outside,
      load = { disk.also { delay(DISK_MILLIS) } },
      save = ::save,
    )

  private fun TestScope.advance(millis: Long) {
    advanceTimeBy(millis)
    runCurrent()
  }

  private fun changeOutside(text: String) {
    disk = text
    outside.value++
  }

  @Test
  fun followsTheStore() = runTest {
    val stored = stored()
    assertEquals("none", stored.value.value)
    advance(DISK_MILLIS)
    assertEquals("disk", stored.value.value)
    changeOutside("disk,theirs")
    advance(DISK_MILLIS)
    assertEquals("disk,theirs", stored.value.value)
  }

  @Test
  fun anEditMadeBeforeTheChangeIsSeenKeepsBoth() = runTest {
    val stored = stored()
    advance(DISK_MILLIS)
    changeOutside("disk,theirs")
    stored.update("disk,mine")
    advance(3 * DISK_MILLIS)
    assertEquals("disk,mine,theirs", disk)
    assertEquals(disk, stored.value.value)
  }

  @Test
  fun anEditMadeWhileTheChangeIsReadIsNotReplaced() = runTest {
    val stored = stored()
    advance(DISK_MILLIS)
    changeOutside("disk,theirs")
    advance(DISK_MILLIS / 2)
    stored.update("disk,mine")
    advance(DISK_MILLIS / 2)
    assertEquals("disk,mine", stored.value.value)
    advance(DISK_MILLIS)
    assertEquals("disk,mine,theirs", stored.value.value)
  }

  @Test
  fun anEditMadeDuringACombiningSaveKeepsAllThree() = runTest {
    val stored = stored()
    advance(DISK_MILLIS)
    disk = "disk,theirs"
    stored.update("disk,mine")
    advance(DISK_MILLIS / 2)
    stored.update("disk,mine,more")
    advance(2 * DISK_MILLIS)
    assertEquals("disk,mine,more,theirs", disk)
    // Each save names the version its edit started from, so that nothing counts as an edit twice.
    assertEquals(listOf("disk,mine" to "disk", "disk,mine,more" to "disk,mine"), saves)
    assertEquals(disk, stored.value.value)
  }

  @Test
  fun waitingForTheSaveStartsFromWhatIsStored() = runTest {
    val stored = stored()
    val done = async { stored.updateAndWait { "$it,window" } }
    advance(DISK_MILLIS)
    assertEquals("disk", disk)
    done.await()
    assertEquals("disk,window", disk)
  }
}
