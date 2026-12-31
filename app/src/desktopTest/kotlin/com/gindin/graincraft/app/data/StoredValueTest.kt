package com.gindin.graincraft.app.data

import java.io.IOException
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
abstract class StoredValueTestBase {
  protected var disk = "disk"
  protected val outside = MutableStateFlow(0)
  protected val saves = mutableListOf<Pair<String, String>>()
  protected val notices = StoreNotices()

  /** When set, reading and saving throw it, as a failing disk would. */
  protected var broken: Exception? = null

  protected suspend fun save(value: String, basedOn: String): String {
    saves += value to basedOn
    delay(DISK_MILLIS)
    broken?.let { throw it }
    val added = disk.split(",") - basedOn.split(",").toSet()
    disk = if (disk == basedOn) value else (value.split(",") + added).distinct().joinToString(",")
    return disk
  }

  internal fun TestScope.stored() =
    StoredValue(
      "none",
      backgroundScope,
      outside,
      notices,
      "your words",
      load = {
        delay(DISK_MILLIS)
        broken?.let { throw it }
        disk
      },
      save = ::save,
    )

  protected fun TestScope.advance(millis: Long) {
    advanceTimeBy(millis)
    runCurrent()
  }

  protected fun changeOutside(text: String) {
    disk = text
    outside.value++
  }
}

class StoredValueTest : StoredValueTestBase() {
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

/** Reads and saves that fail. */
class StoredValueFailureTest : StoredValueTestBase() {
  @Test
  fun aFailedSaveIsToldAndKeptForTheNextChange() = runTest {
    val stored = stored()
    advance(DISK_MILLIS)
    broken = IOException("No space left on device")
    stored.update("disk,mine")
    advance(DISK_MILLIS)
    assertEquals("disk", disk)
    assertEquals("disk,mine", stored.value.value)
    assertEquals(
      listOf(
        "Couldn't save your words: No space left on device. " +
          "The app tries again with your next change.",
      ),
      notices.pending.value,
    )

    broken = null
    changeOutside("disk,theirs")
    stored.update("disk,mine,more")
    advance(3 * DISK_MILLIS)
    // The unsaved change still counts as one, so theirs is kept beside it.
    assertEquals("disk,mine,more,theirs", disk)
    assertEquals(disk, stored.value.value)
  }

  @Test
  fun flushSavesWhatAnEarlierSaveCouldNot() = runTest {
    val stored = stored()
    advance(DISK_MILLIS)
    broken = IOException("busy")
    stored.update("disk,mine")
    advance(DISK_MILLIS)
    broken = null
    stored.flush()
    assertEquals("disk,mine", disk)
    val before = saves.size
    stored.flush()
    assertEquals(before, saves.size)
  }

  @Test
  fun aFailedReadIsToldAndTheNextOneStillHappens() = runTest {
    broken = IOException("Input/output error")
    val stored = stored()
    advance(DISK_MILLIS)
    assertEquals(
      listOf("Couldn't read your words: Input/output error."),
      notices.pending.value,
    )
    broken = null
    changeOutside("disk,theirs")
    advance(DISK_MILLIS)
    assertEquals("disk,theirs", stored.value.value)
  }
}
