package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.app.testutil.InMemoryRemote
import com.jaygindin.graincraft.app.testutil.TestDevice
import com.jaygindin.graincraft.app.testutil.syncedBoard
import com.jaygindin.graincraft.core.design.DesignJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val MINUTE = 60_000L

/** Two devices and a provider; every test runs with and without a provider that checks writes. */
abstract class SyncTestBase {
  protected class Setup(refusesStaleWrites: Boolean) {
    var now = 1_000_000L
    val remote = InMemoryRemote(refusesStaleWrites)
    val laptop = TestDevice("Laptop", remote) { now }
    val phone = TestDevice("Phone", remote) { now }

    /** Both devices joined, with board `a` named One on each. */
    suspend fun agreeOnOne() {
      laptop.save("a", "One")
      laptop.join()
      phone.join()
      later()
      laptop.sync()
    }

    fun later(millis: Long = 10 * MINUTE) {
      now += millis
    }

    /** Syncs until nothing can be left to pass on, and checks that both devices agree. */
    suspend fun settle() {
      repeat(3) {
        later()
        laptop.sync()
        phone.sync()
      }
      assertEquals(laptop.boards, phone.boards)
      assertEquals(laptop.trashed, phone.trashed)
      assertIs<SyncStatus.UpToDate>(laptop.engine.status.value)
      assertIs<SyncStatus.UpToDate>(phone.engine.status.value)
    }
  }

  protected fun inBothModes(test: suspend TestScope.(Setup) -> Unit) {
    for (mode in listOf(false, true)) runTest { test(Setup(mode)) }
  }
}

/** Changes on one device or both, with nothing going wrong. */
class SyncEngineTest : SyncTestBase() {
  @Test
  fun nothingHappensBeforeJoining() = inBothModes { s ->
    s.laptop.save("a", "One")
    s.laptop.sync()
    assertTrue(s.remote.files.isEmpty())
    assertEquals(SyncStatus.Idle, s.laptop.engine.status.value)
  }

  @Test
  fun aBoardReachesTheOtherDeviceAndThenNothingIsWritten() = inBothModes { s ->
    s.agreeOnOne()
    assertEquals(listOf("One"), s.phone.boards)
    val writes = s.remote.writes
    s.settle()
    assertEquals(writes, s.remote.writes)
  }

  @Test
  fun anEditOnEitherDeviceReachesTheOther() = inBothModes { s ->
    s.agreeOnOne()
    s.phone.save("a", "Two")
    s.phone.sync()
    s.laptop.sync()
    assertEquals(listOf("Two"), s.laptop.boards)
  }

  @Test
  fun editsOnBothDevicesKeepBothBoards() = inBothModes { s ->
    s.agreeOnOne()
    s.phone.recordEvents(backgroundScope)
    s.laptop.save("a", "Two")
    s.phone.save("a", "Three")
    s.laptop.sync()
    s.phone.sync()
    assertEquals(2, s.remote.files.size, "the copy goes up in the same sync")
    s.settle()
    assertEquals(listOf("Three (from Phone)", "Two"), s.laptop.boards)
    val copy = assertIs<SyncEvent.CopyKept>(s.phone.events.single())
    assertEquals("a" to "Three (from Phone)", copy.originalId to copy.copyName)
  }

  @Test
  fun deletingAndRestoringReachTheOtherDevice() = inBothModes { s ->
    s.agreeOnOne()
    s.laptop.trash("a")
    s.settle()
    assertEquals(emptyList<String>() to listOf("One"), s.phone.boards to s.phone.trashed)
    s.phone.restore("a")
    s.settle()
    assertEquals(listOf("One") to emptyList<String>(), s.laptop.boards to s.laptop.trashed)
    s.laptop.trash("a")
    s.settle()
    s.phone.purge("a")
    s.settle()
    assertEquals(emptyList(), s.laptop.trashed)
    assertTrue(s.remote.files.isEmpty())
  }

  @Test
  fun anEditOutlivesADeletionElsewhere() = inBothModes { s ->
    s.agreeOnOne()
    s.laptop.trash("a")
    s.phone.save("a", "Two")
    s.laptop.sync()
    s.phone.sync()
    s.settle()
    assertEquals(listOf("Two") to emptyList<String>(), s.laptop.boards to s.laptop.trashed)
  }

  @Test
  fun aBoardRemovedAtTheProviderGoesToTheTrash() = inBothModes { s ->
    s.agreeOnOne()
    s.laptop.save("b", "Other")
    s.settle()
    s.remote.files.remove(SyncPaths.design("a"))
    s.settle()
    assertEquals(listOf("Other") to listOf("One"), s.phone.boards to s.phone.trashed)
  }

  @Test
  fun aBoardEditedAndThenDeletedCanStillBeRestored() = inBothModes { s ->
    s.agreeOnOne()
    s.phone.save("a", "Two")
    s.phone.trash("a")
    s.laptop.save("a", "Three")
    s.laptop.sync()
    s.phone.sync()
    s.settle()
    assertEquals(listOf("Three") to listOf("Two"), s.laptop.boards to s.laptop.trashed)
  }

  @Test
  fun theSameBoardWithOtherSaveCountersIsNoConflict() = inBothModes { s ->
    s.agreeOnOne()
    s.laptop.save("a", "Two", revision = 5)
    s.phone.save("a", "Two", revision = 9)
    s.laptop.sync()
    s.phone.sync()
    s.settle()
    assertEquals(listOf("Two"), s.phone.boards)
  }

  @Test
  fun aSchemaOneBoardIsNotRewrittenForItsFormatting() = inBothModes { s ->
    val compact = DesignJson.encode(syncedBoard("a", "One")).replace("\n", " ")
    s.laptop.put(SyncPaths.design("a"), compact)
    s.laptop.join()
    s.phone.join()
    assertEquals(compact, s.phone.files.files.getValue(SyncPaths.design("a")).text)
  }
}

/** Two devices, or the app and a sync, writing at the same moment. */
class SyncOverwriteTest : SyncTestBase() {
  @Test
  fun saveDuringSyncIsNotOverwritten() = inBothModes { s ->
    s.agreeOnOne()
    s.laptop.save("a", "Two")
    s.laptop.sync()
    s.phone.files.beforeReplace = { s.phone.save("a", "Three") }
    s.phone.sync()
    s.settle()
    assertEquals(listOf("Three (from Phone)", "Two"), s.phone.boards)
  }

  @Test
  fun aWriteLandingInTheGapLosesNeitherBoard() = inBothModes { s ->
    s.agreeOnOne()
    s.laptop.save("a", "Two")
    s.phone.save("a", "Three")
    s.remote.inTheGap = { s.laptop.sync() }
    s.phone.sync()
    s.settle()
    assertEquals(2, s.phone.boards.size)
    assertEquals(setOf("Two", "Three"), s.phone.boards.map { it.substringBefore(" (") }.toSet())
  }

  @Test
  fun anOverwriteIsRepairedAfterSeveralQuickSaves() = inBothModes { s ->
    s.agreeOnOne()
    s.phone.save("a", "Theirs")
    s.remote.inTheGap = {
      for (name in listOf("Two", "Three", "Four")) {
        s.later(5_000)
        s.laptop.save("a", name)
        s.laptop.sync()
      }
    }
    s.phone.sync()
    s.settle()
    assertEquals(setOf("Four", "Theirs"), s.phone.boards.map { it.substringBefore(" (") }.toSet())
  }

  @Test
  fun anEditUploadedJustBeforeTheDeletionIsNoticedAtOnce() = inBothModes { s ->
    s.agreeOnOne()
    s.phone.trash("a")
    // This lands during the write to the trash, before the delete looks at the file.
    s.remote.inTheGap = {
      s.laptop.save("a", "Two")
      s.laptop.sync()
    }
    s.phone.sync()
    assertEquals(listOf("Two"), s.phone.boards)
  }

  @Test
  fun aDeletionLandingOnAnUploadedEditKeepsTheEdit() = inBothModes { s ->
    s.agreeOnOne()
    s.phone.trash("a")
    // The first gap is the write to the trash, so the edit goes in just before the delete.
    s.remote.inTheGap = {
      s.remote.inTheGap = {
        s.laptop.save("a", "Two")
        s.laptop.sync()
      }
    }
    s.phone.sync()
    s.settle()
    assertEquals(listOf("Two"), s.phone.boards)
  }

  @Test
  fun anUploadCanStillBeOverwrittenAfterTheBoardIsSavedUnchanged() = inBothModes { s ->
    s.agreeOnOne()
    s.phone.save("a", "Theirs")
    s.remote.inTheGap = {
      s.laptop.save("a", "Two")
      s.laptop.sync()
      s.laptop.save("a", "Two", revision = 99)
      s.laptop.sync()
    }
    s.phone.sync()
    s.settle()
    assertEquals(setOf("Two", "Theirs"), s.phone.boards.map { it.substringBefore(" (") }.toSet())
  }

  @Test
  fun aBoardDeletedElsewhereJustAfterAnUploadStaysDeleted() = inBothModes { s ->
    s.agreeOnOne()
    s.laptop.save("a", "Two")
    s.laptop.sync()
    s.phone.sync()
    s.phone.trash("a")
    s.phone.sync()
    s.laptop.sync()
    assertEquals(emptyList<String>() to listOf("Two"), s.laptop.boards to s.laptop.trashed)
  }

  @Test
  fun aHistoryTooLongToTellNeverLosesABoard() = inBothModes { s ->
    s.agreeOnOne()
    s.laptop.save("a", "Mine")
    s.laptop.sync()
    repeat(12) {
      s.phone.sync()
      s.phone.save("a", "Theirs $it")
      s.phone.sync()
    }
    val history = s.remote.files.values.single().first.history
    assertTrue(history == null || history.size == 10, "a provider has little room for it")
    s.laptop.save("a", "Mine again")
    s.settle()
    val names = s.laptop.boards.map { it.substringBefore(" (") }
    assertEquals(setOf("Mine again", "Theirs 11"), names.toSet())
  }
}

/** Interruptions, missing files and files the app cannot read. */
class SyncFailureTest : SyncTestBase() {
  @Test
  fun restartAfterDownloadMakesNoCopy() = inBothModes { s ->
    s.agreeOnOne()
    val before = s.phone.states.state
    s.laptop.save("a", "Two")
    s.laptop.sync()
    s.phone.sync()
    s.phone.states.state = before
    s.settle()
    assertEquals(listOf("Two"), s.phone.boards)
  }

  @Test
  fun aConflictInterruptedAfterItsCopyMakesOneCopy() = inBothModes { s ->
    s.agreeOnOne()
    val before = s.phone.states.state
    val board = SyncPaths.design("a")
    s.laptop.save("a", "Two")
    s.phone.save("a", "Three")
    val edited = s.phone.files.files.getValue(board)
    s.laptop.sync()
    s.phone.sync()
    val copyId = s.phone.files.files.keys.mapNotNull(SyncPaths::designId).single { it != "a" }
    s.phone.states.state = before
    s.phone.files.files[board] = edited
    // Stopped before the copy went up, and edited before the next sync.
    s.remote.files.remove(SyncPaths.design(copyId))
    s.phone.save(copyId, "Copy edited since")
    s.settle()
    assertEquals(listOf("Copy edited since", "Two"), s.phone.boards)
  }

  @Test
  fun missingFolderPausesAndKeepsEverything() = inBothModes { s ->
    s.agreeOnOne()
    s.remote.files.clear()
    s.remote.folderExists = false
    s.phone.sync()
    assertEquals(SyncStatus.FolderMissing, s.phone.engine.status.value)
    assertEquals(listOf("One") to emptyList<String>(), s.phone.boards to s.phone.trashed)
    assertTrue(s.remote.files.isEmpty())
    s.phone.engine.uploadAgain()
    s.phone.sync()
    s.settle()
    assertEquals(listOf("One"), s.laptop.boards)
  }

  @Test
  fun anEmptiedFolderPausesToo() = inBothModes { s ->
    s.agreeOnOne()
    s.remote.files.clear()
    s.phone.sync()
    assertEquals(SyncStatus.FolderMissing, s.phone.engine.status.value)
    assertEquals(listOf("One"), s.phone.boards)
  }

  @Test
  fun aLibraryEmptiedOnThisDeviceComesBack() = inBothModes { s ->
    s.agreeOnOne()
    s.phone.files.files.clear()
    s.settle()
    assertEquals(listOf("One") to emptyList<String>(), s.phone.boards to s.phone.trashed)
  }

  @Test
  fun aDeletionStoppedHalfWayIsFinishedLater() = inBothModes { s ->
    s.agreeOnOne()
    s.phone.trash("a")
    // The listing, then the write to the trash, then the delete.
    s.remote.failAt = 3
    s.phone.sync()
    assertEquals(2, s.remote.files.size)
    s.later()
    s.phone.sync()
    if (s.remote.files.values.all { it.first.history != null })
      assertEquals(emptyList<String>() to listOf("One"), s.phone.boards to s.phone.trashed)
    s.settle()
  }

  @Test
  fun filesTheAppCannotReadAreLeftAlone() = inBothModes { s ->
    s.agreeOnOne()
    val newer = """{"schemaVersion": 99}"""
    s.remote.putByHand(SyncPaths.design("a"), newer)
    s.remote.putByHand(SyncPaths.design("b"), "{")
    s.laptop.save("a", "Two")
    s.laptop.save("c", "Third")
    s.laptop.sync()
    assertEquals(listOf("Third", "Two"), s.laptop.boards)
    assertEquals(newer, s.remote.text(SyncPaths.design("a")))
    assertEquals("{", s.remote.text(SyncPaths.design("b")))
    val status = assertIs<SyncStatus.UpToDate>(s.laptop.engine.status.value)
    assertEquals(
      setOf(
        FileProblem(SyncPaths.design("a"), FileHealth.NEWER),
        FileProblem(SyncPaths.design("b"), FileHealth.DAMAGED),
      ),
      status.problems.toSet(),
    )
  }

  @Test
  fun aFailingDiskBecomesAStatus() = inBothModes { s ->
    s.agreeOnOne()
    s.phone.states.failing = true
    s.phone.sync()
    assertEquals(SyncStatus.LocalFailure, s.phone.engine.status.value)
    s.phone.states.failing = false
    s.settle()
  }

  @Test
  fun problemsBecomeAStatus() = inBothModes { s ->
    s.agreeOnOne()
    val expected =
      mapOf(
        RemoteProblem.OFFLINE to SyncStatus.Waiting,
        RemoteProblem.OTHER to SyncStatus.Waiting,
        RemoteProblem.SIGN_IN to SyncStatus.SignInAgain,
        RemoteProblem.FULL to SyncStatus.StorageFull,
      )
    for ((problem, status) in expected) {
      s.remote.problem = problem
      s.remote.failAt = 1
      s.laptop.sync()
      assertEquals(status, s.laptop.engine.status.value)
    }
  }

  @Test
  fun aFailureAtAnyCallIsMadeGoodByTheNextSync() = inBothModes { first ->
    val mode =
      first.remote.let {
        it.putByHand("x", "")
        it.files.getValue("x").first.history == null
      }
    for (call in 1..12) {
      val s = Setup(mode)
      s.agreeOnOne()
      s.laptop.save("b", "Gone")
      s.settle()
      s.laptop.save("a", "Two")
      s.laptop.trash("b")
      s.laptop.sync()
      s.phone.save("a", "Three")
      s.phone.save("c", "New")
      s.remote.failAt = call
      s.phone.sync()
      s.remote.failAt = null
      s.settle()
      assertEquals(listOf("New", "Three (from Phone)", "Two"), s.laptop.boards, "call $call")
      assertEquals(listOf("Gone"), s.laptop.trashed, "call $call")
    }
  }
}
