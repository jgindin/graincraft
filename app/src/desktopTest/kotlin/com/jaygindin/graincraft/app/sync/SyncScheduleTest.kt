package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.app.testutil.InMemoryRemote
import com.jaygindin.graincraft.app.testutil.TestDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

/** Notes when each sync asks for the listing, and answers after [answerMillis]. */
@OptIn(ExperimentalCoroutinesApi::class)
private class TimedRemote(private val scope: TestScope) : RemoteFiles {
  val memory = InMemoryRemote(refusesStaleWrites = false)
  val seconds = mutableListOf<Long>()
  var offline = false
  var problem = RemoteProblem.OFFLINE
  var answerMillis = 0L
  var ignoresCancelling = false

  override suspend fun list(): Listing {
    seconds += scope.currentTime / 1000
    if (ignoresCancelling) withContext(NonCancellable) { delay(answerMillis) }
    else delay(answerMillis)
    if (offline) throw RemoteException(problem)
    return memory.list()
  }

  override suspend fun read(file: RemoteFile) = memory.read(file)

  override suspend fun write(path: String, text: String, expected: RemoteFile?, info: WriteInfo) =
    memory.write(path, text, expected, info)

  override suspend fun delete(file: RemoteFile) = memory.delete(file)
}

/** One device and its schedule; it can have the folder while [claimable]. */
@OptIn(ExperimentalCoroutinesApi::class)
private class Laptop(private val scope: TestScope, var claimable: Boolean = true) {
  var claims = 0

  val remote = TimedRemote(scope)
  val device = TestDevice("Laptop", remote) { scope.currentTime }
  val schedule =
    SyncSchedule(device.engine, device.files.saved) {
      if (claimable) SyncClaim { claims-- }.also { claims++ } else null
    }
  lateinit var job: Job

  suspend fun start() {
    device.join()
    remote.seconds.clear()
    job = scope.backgroundScope.launch { schedule.run() }
    scope.runCurrent()
  }

  suspend fun save(name: String) {
    device.save("a", name)
    device.files.saved.emit(Unit)
    scope.runCurrent()
  }

  fun after(seconds: Long) {
    scope.advanceTimeBy(seconds * 1000)
    scope.runCurrent()
  }

  val status
    get() = device.engine.status.value

  val uploaded
    get() = remote.memory.text(SyncPaths.design("a"))
}

@OptIn(ExperimentalCoroutinesApi::class)
class SyncScheduleTest {
  @Test
  fun syncsAtTheStartAndEveryFiveMinutes() = runTest {
    val laptop = Laptop(this).apply { start() }
    laptop.after(601)
    assertEquals(listOf(0L, 300L, 600L), laptop.remote.seconds)
  }

  @Test
  fun syncsFiveSecondsAfterTheLastSave() = runTest {
    val laptop = Laptop(this).apply { start() }
    laptop.after(10)
    laptop.save("One")
    laptop.after(3)
    laptop.save("Two")
    laptop.after(4)
    assertNull(laptop.uploaded)
    laptop.after(1)
    assertTrue("Two" in laptop.uploaded.orEmpty())
    assertEquals(listOf(0L, 18L), laptop.remote.seconds.distinct())
  }

  @Test
  fun aSaveDuringASyncIsSentByTheNext() = runTest {
    val laptop = Laptop(this)
    laptop.remote.answerMillis = 20_000
    laptop.start()
    laptop.after(1)
    laptop.save("One")
    laptop.after(20)
    assertEquals(2, laptop.remote.seconds.size)
  }

  @Test
  fun retriesWithGrowingGapsAndStartsOverOnceItWorks() = runTest {
    val laptop = Laptop(this)
    laptop.start()
    laptop.remote.offline = true
    laptop.after(300 + 30 + 60 + 120 + 240 + 300 + 299)
    assertEquals(listOf(0L, 300, 330, 390, 510, 750, 1050), laptop.remote.seconds)
    laptop.remote.offline = false
    laptop.after(1)
    laptop.remote.offline = true
    laptop.after(300 + 30)
    assertEquals(listOf(1350L, 1650, 1680), laptop.remote.seconds.drop(7))
  }

  @Test
  fun aFailingDiskIsRetriedToo() = runTest {
    val laptop = Laptop(this).apply { start() }
    laptop.device.states.failing = true
    laptop.after(300)
    laptop.device.states.failing = false
    laptop.after(30)
    assertEquals(listOf(0L, 330), laptop.remote.seconds)
  }

  @Test
  fun aProblemOnlyTheOwnerCanSolveIsNotRetriedSooner() = runTest {
    val laptop = Laptop(this).apply { start() }
    laptop.remote.offline = true
    laptop.remote.problem = RemoteProblem.SIGN_IN
    laptop.after(601)
    assertEquals(listOf(0L, 300, 600), laptop.remote.seconds)
  }

  @Test
  fun syncNowDoesNotWait() = runTest {
    val laptop = Laptop(this).apply { start() }
    laptop.after(7)
    laptop.schedule.syncNow()
    laptop.after(0)
    assertEquals(listOf(0L, 7), laptop.remote.seconds)
    assertTrue(laptop.status is SyncStatus.UpToDate)
  }

  @Test
  fun onlyTheCopyOfTheAppWithTheFolderSyncsIt() = runTest {
    val laptop = Laptop(this, claimable = false).apply { start() }
    laptop.save("One")
    laptop.schedule.finish()
    assertEquals(emptyList(), laptop.remote.seconds)
    assertTrue(laptop.schedule.elsewhere.value)
    // The other copy was closed.
    laptop.claimable = true
    laptop.after(301)
    assertTrue(laptop.uploaded != null)
    assertFalse(laptop.schedule.elsewhere.value)
    laptop.after(300)
    assertEquals(1, laptop.claims)
    laptop.job.cancel()
    laptop.after(0)
    assertEquals(0, laptop.claims)
  }
}

/** The last sync before the app closes. */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncOnClosingTest {
  @Test
  fun closingSendsWhatWasJustSaved() = runTest {
    val laptop = Laptop(this).apply { start() }
    laptop.save("One")
    laptop.schedule.finish()
    assertTrue("One" in laptop.uploaded.orEmpty())
    assertEquals(0, currentTime)
  }

  @Test
  fun closingWithNothingToSendDoesNotSync() = runTest {
    val laptop = Laptop(this).apply { start() }
    laptop.after(2)
    laptop.schedule.finish()
    assertEquals(listOf(0L), laptop.remote.seconds)
  }

  @Test
  fun closingTriesAgainAfterAFailedSync() = runTest {
    val laptop = Laptop(this).apply { start() }
    laptop.remote.offline = true
    laptop.save("One")
    laptop.after(6)
    laptop.remote.offline = false
    laptop.schedule.finish()
    assertTrue("One" in laptop.uploaded.orEmpty())
  }

  @Test
  fun closingSendsWhatAnEarlierRunCouldNot() = runTest {
    val laptop = Laptop(this)
    laptop.remote.offline = true
    laptop.start()
    laptop.device.save("a", "One")
    laptop.remote.offline = false
    laptop.schedule.finish()
    assertTrue("One" in laptop.uploaded.orEmpty())
  }

  @Test
  fun closingWaitsFiveSecondsAtMost() = runTest {
    val laptop = Laptop(this).apply { start() }
    laptop.save("One")
    laptop.remote.answerMillis = 60_000
    laptop.remote.ignoresCancelling = true
    // The window's own coroutine must end too, not only the call.
    launch { laptop.schedule.finish() }.join()
    assertEquals(5_000, currentTime)
  }
}
