package com.jaygindin.graincraft.app.sync.drive

import com.jaygindin.graincraft.app.sync.RemoteException
import com.jaygindin.graincraft.app.sync.RemoteFile
import com.jaygindin.graincraft.app.sync.RemoteFiles
import com.jaygindin.graincraft.app.sync.RemoteProblem
import com.jaygindin.graincraft.app.sync.SyncPaths
import com.jaygindin.graincraft.app.sync.WriteInfo
import com.jaygindin.graincraft.app.sync.WriteResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

private const val SHOP = SyncPaths.SHOP
private const val A_FILE = "a.graincraft.json"
private val BOARD = SyncPaths.design("a")

private fun info(vararg history: String, device: String = "Laptop") =
  WriteInfo(history.toList(), device, 1_000)

abstract class DriveTestBase {
  protected var now = 1_000_000L
  protected val drive = FakeDrive { now }
  protected val contents = drive.contents
  protected val laptop = drive.connect()
  protected val phone = drive.connect()

  protected suspend fun RemoteFiles.put(path: String, text: String, info: WriteInfo = info("w1")) =
    assertIs<WriteResult.Written>(write(path, text, find(path), info)).file

  protected suspend fun RemoteFiles.find(path: String): RemoteFile? =
    list().files.find { it.path == path }
}

/** The app's folder in Drive, and what two devices make of it at the same moment. */
class DriveFolderTest : DriveTestBase() {
  @Test
  fun theFolderIsOneThePersonSeesAndIsMadeOnce() = runTest {
    laptop.put(BOARD, "one")
    laptop.put(SyncPaths.design("b"), "two")
    phone.put(SHOP, "shop")
    val root = contents.named("GrainCraft Studio").single()
    assertEquals(listOf("drive"), root.parents)
    assertEquals(listOf(root.id), contents.named("designs").single().parents)
    assertEquals(listOf(root.id), contents.named(SHOP).single().parents)
    assertEquals(contents.named("designs").map { it.id }, contents.named(A_FILE).single().parents)
  }

  @Test
  fun aFolderTheOwnerRenamedOrMovedIsStillFound() = runTest {
    laptop.put(BOARD, "one")
    contents.put(
      contents.named("GrainCraft Studio").single().copy(name = "Boards", parents = listOf("x")),
    )
    contents.put(contents.named("designs").single().copy(name = "My designs"))
    assertEquals("one", phone.read(phone.find(BOARD)!!))
    phone.put(SyncPaths.design("b"), "two")
    assertEquals(emptyList(), contents.named("GrainCraft Studio"))
  }

  @Test
  fun aFolderInTheTrashIsGone() = runTest {
    laptop.put(BOARD, "one")
    contents.trashByHand("GrainCraft Studio")
    val listing = laptop.list()
    assertEquals(false, listing.folderExists)
    assertEquals(emptyList(), listing.files)
    laptop.put(BOARD, "again")
    assertEquals("again", phone.read(phone.find(BOARD)!!))
  }

  @Test
  fun anotherAppFolderOfAnotherNameIsLeftAlone() = runTest {
    laptop.put(BOARD, "one")
    val other = drive.connect("Another")
    assertEquals(false, other.list().folderExists)
    other.put(BOARD, "other")
    assertEquals("one", laptop.read(laptop.find(BOARD)!!))
  }

  @Test
  fun foldersMadeTwiceBecomeOne() = runTest {
    laptop.list()
    phone.list()
    // Laptop has looked and found no folder when Phone makes one.
    drive.inTheGap = {
      now += 5
      phone.write(SyncPaths.design("b"), "phone", null, info("p1"))
      now += 5
    }
    laptop.write(BOARD, "laptop", null, info("w1"))
    val older = contents.named("GrainCraft Studio").minBy { it.createdTime }

    val boards = setOf(BOARD, SyncPaths.design("b"))
    assertEquals(boards, phone.list().files.map { it.path }.toSet())
    assertEquals(boards, laptop.list().files.map { it.path }.toSet())
    // Empty, but another device may still be using it.
    assertEquals(2, contents.named("GrainCraft Studio").size)
    now += 11 * 60_000
    repeat(2) { laptop.list() }
    assertEquals(older, contents.named("GrainCraft Studio").single())
    assertEquals(1, contents.named("designs").size)
    val texts = phone.list().files.associate { it.path to phone.read(it) }
    assertEquals(mapOf(BOARD to "laptop", SyncPaths.design("b") to "phone"), texts)
  }

  @Test
  fun aSpareFolderStaysUntilItIsSeenEmpty() = runTest {
    laptop.list()
    drive.inTheGap = { phone.write(SyncPaths.design("b"), "phone", null, info("p1")) }
    laptop.write(BOARD, "laptop", null, info("w1"))
    now += 11 * 60_000
    laptop.list()
    assertEquals(2, contents.named("GrainCraft Studio").size)
    laptop.list()
    assertEquals(1, contents.named("GrainCraft Studio").size)
  }

  @Test
  fun aFileMadeTwiceIsTheOlderAndTheOtherGoesToDrivesTrash() = runTest {
    laptop.put(SHOP, "shop")
    // With the designs folder there, the next request makes the file itself.
    laptop.put(SyncPaths.design("b"), "b")
    phone.list()
    drive.inTheGap = {
      phone.write(BOARD, "phone", null, info("p1"))
      now += 5
    }
    laptop.write(BOARD, "laptop", null, info("w1"))
    assertEquals(2, contents.named(A_FILE).size)
    val found = laptop.find(BOARD)!!
    assertEquals(listOf("p1"), found.history)
    assertEquals("phone", laptop.read(found))
    assertEquals("phone", contents.textOf(A_FILE))
  }

  @Test
  fun anOldVersionTakenOutOfDrivesTrashDoesNotReplaceTheOneMadeFromIt() = runTest {
    laptop.put(BOARD, "old", info("w1"))
    val old = contents.named(A_FILE).single()
    contents.trashByHand(A_FILE)
    now += 1000
    laptop.put(BOARD, "new", info("w2", "w1"))
    contents.put(old)
    assertEquals("new", phone.read(phone.find(BOARD)!!))
    assertEquals("new", contents.textOf(A_FILE))
  }
}

class GoogleDriveFilesTest : DriveTestBase() {
  @Test
  fun aFileReplacedByHandIsAnotherVersion() = runTest {
    val one = laptop.put(BOARD, "one")
    contents.replaceByHand(A_FILE, "by hand")
    assertEquals(WriteResult.ChangedMeanwhile, laptop.write(BOARD, "x", one, info("w2", "w1")))
    val found = phone.find(BOARD)!!
    assertNotEquals(one.version, found.version)
    assertEquals("by hand", phone.read(found))
  }

  @Test
  fun aFileMovedOrRenamedByHandHasChanged() = runTest {
    val one = laptop.put(BOARD, "one")
    val item = contents.named(A_FILE).single()
    contents.put(item.copy(name = "mine.json"))
    assertEquals(false, laptop.delete(one))
    contents.put(item.copy(parents = listOf("drive")))
    assertEquals(false, laptop.delete(one))
    assertNull(phone.find(BOARD))
    contents.put(item)
    assertEquals(true, laptop.delete(one))
  }

  @Test
  fun aFileGoneBeforeItIsReadIsAProblemForTheNextSync() = runTest {
    val one = laptop.put(BOARD, "one")
    contents.items.remove(contents.named(A_FILE).single().id)
    assertEquals(false, laptop.delete(one))
    assertEquals(WriteResult.ChangedMeanwhile, laptop.write(BOARD, "x", one, info("w2", "w1")))
    assertEquals(RemoteProblem.OTHER, assertFailsWith<RemoteException> { laptop.read(one) }.problem)
  }

  @Test
  fun aWriteLandingInTheGapShowsInTheHistory() = runTest {
    val one = laptop.put(BOARD, "one")
    phone.list()
    drive.inTheGap = { phone.write(BOARD, "phone", one, info("p1", "w1")) }
    laptop.write(BOARD, "laptop", one, info("w2", "w1"))
    assertEquals(listOf("w2", "w1"), phone.find(BOARD)?.history)
  }

  @Test
  fun aFullHistoryAndALongDeviceNameFit() = runTest {
    val history = Array(10) { "abcdef0$it" }
    val written = laptop.put(BOARD, "one", info(*history, device = "Werkstatt-Gerät ü".repeat(20)))
    assertEquals(history.toList(), written.history)
    assertTrue(written.device.orEmpty().startsWith("Werkstatt-Gerät üWerkstatt"))
  }

  @Test
  fun aListingOfManyPagesIsWhole() = runTest {
    repeat(7) { laptop.put(SyncPaths.design("b$it"), "$it") }
    drive.pageSize = 3
    assertEquals(7, phone.list().files.size)
  }

  @Test
  fun theContentsAndTheirHistoryTravelTogether() = runTest {
    laptop.put(BOARD, "one")
    assertTrue(""""history":"w1"""" in drive.uploads.single(), drive.uploads.single())
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DriveFailureTest : DriveTestBase() {
  private suspend fun problem(call: suspend () -> Unit): RemoteProblem =
    assertFailsWith<RemoteException> { call() }.problem

  @Test
  fun aRefusedTokenIsRenewedOnce() = runTest {
    laptop.put(BOARD, "one")
    drive.expired += listOf("access-1")
    assertEquals(1, laptop.list().files.size)
    drive.expired += (1..99).map { "access-$it" }
    assertEquals(RemoteProblem.SIGN_IN, problem { laptop.list() })
  }

  @Test
  fun aFullDriveAndAMissingPermissionAreNotTriedAgain() = runTest {
    for ((reason, expected) in
      listOf(
        "storageQuotaExceeded" to RemoteProblem.FULL,
        "insufficientPermissions" to RemoteProblem.SIGN_IN,
        "dailyLimitExceeded" to RemoteProblem.OTHER,
      )) {
      drive.refusals += Refusal(403, reason)
      assertEquals(expected, problem { laptop.list() })
    }
    assertEquals(0, currentTime)
  }

  @Test
  fun aBusyDriveIsAskedAgainWithGrowingPauses() = runTest {
    laptop.list()
    drive.refusals +=
      listOf(Refusal(403, "userRateLimitExceeded"), Refusal(429, "rateLimitExceeded"), Refusal(503))
    laptop.list()
    assertTrue(currentTime in 7_000..10_000, "$currentTime")
    repeat(4) { drive.refusals += Refusal(503) }
    assertEquals(RemoteProblem.OTHER, problem { laptop.list() })
    assertEquals(0, drive.refusals.size)
  }

  @Test
  fun aChangeThatMayHaveHappenedIsNotRepeated() = runTest {
    laptop.put(BOARD, "one")
    val one = laptop.find(BOARD)!!
    drive.requests.clear()
    drive.refusals += listOf(Refusal(429), Refusal(429))
    laptop.write(BOARD, "two", one, info("w2", "w1"))
    assertEquals(4, drive.requests.size)
    val two = laptop.find(BOARD)!!
    drive.requests.clear()
    // The check passes and the upload fails.
    drive.refusals += listOf(null, Refusal(500))
    assertEquals(
      RemoteProblem.OTHER,
      problem { laptop.write(BOARD, "three", two, info("w3", "w2", "w1")) },
    )
    assertEquals(2, drive.requests.size)
  }

  @Test
  fun offlineIsOffline() = runTest {
    drive.failAt = 1
    assertEquals(RemoteProblem.OFFLINE, problem { laptop.list() })
  }
}
