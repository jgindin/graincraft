package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.app.sync.drive.FakeDrive
import com.jaygindin.graincraft.app.testutil.InMemoryRemote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest

// Long enough for a real provider too.
private val CONTRACT_TIMEOUT = 2.minutes
private const val TEXT = "Größe ½\r\n--x"
private const val SHOP = SyncPaths.SHOP
private val BOARD = SyncPaths.design("a")

private fun info(vararg history: String, at: Long = 1_000) =
  WriteInfo(history.toList(), "Laptop", at)

private suspend fun RemoteFiles.put(path: String, text: String, info: WriteInfo = info("w1")) =
  assertIs<WriteResult.Written>(write(path, text, list().files.find { it.path == path }, info)).file

private suspend fun RemoteFiles.find(path: String) = list().files.find { it.path == path }

/**
 * What the engine relies on from every provider.
 *
 * @param providers makes a new provider and gives connections to it, one for each device.
 */
abstract class RemoteFilesContract(private val providers: () -> (() -> RemoteFiles)) {
  private fun devices(test: suspend (RemoteFiles, RemoteFiles) -> Unit) =
    runTest(timeout = CONTRACT_TIMEOUT) {
      val connect = providers()
      test(connect(), connect())
    }

  @Test
  fun startsWithNoFolder() = devices { laptop, _ ->
    assertEquals(Listing(emptyList(), folderExists = false), laptop.list())
  }

  @Test
  fun whatOneDeviceWritesTheOtherFinds() = devices { laptop, phone ->
    val written = laptop.put(BOARD, TEXT, info("w2", "w1", at = 1_234_567))
    laptop.put(SHOP, "shop")
    val listing = phone.list()
    assertTrue(listing.folderExists)
    assertEquals(setOf(BOARD, SHOP), listing.files.map { it.path }.toSet())
    val found = listing.files.single { it.path == BOARD }
    assertEquals(written, found)
    assertEquals(1_234_567, found.changedAtMillis)
    if (found.history != null) assertEquals(listOf("w2", "w1"), found.history)
    assertEquals("Laptop", found.device)
    assertEquals(TEXT, phone.read(found))
  }

  @Test
  fun aNewVersionReplacesTheOld() = devices { laptop, phone ->
    val one = laptop.put(BOARD, "one")
    val two = laptop.put(BOARD, "two", info("w2", "w1", at = 2_000))
    assertNotEquals(one.version, two.version)
    assertEquals(two, phone.find(BOARD))
    assertEquals("two", phone.read(two))
    // The same words written again are another version too.
    assertNotEquals(two.version, laptop.put(BOARD, "two", info("w3", "w2")).version)
  }

  @Test
  fun listingAgainChangesNothing() = devices { laptop, _ ->
    laptop.put(BOARD, "one")
    assertEquals(laptop.list(), laptop.list())
  }

  @Test
  fun aWriteOverAnotherVersionIsRefused() = devices { laptop, phone ->
    val one = laptop.put(BOARD, "one")
    phone.put(BOARD, "two", info("p1", "w1"))
    assertEquals(WriteResult.ChangedMeanwhile, laptop.write(BOARD, "x", one, info("w2")))
    assertEquals("two", phone.read(phone.find(BOARD)!!))
  }

  @Test
  fun aNewFileDoesNotReplaceOneThatIsThere() = devices { laptop, phone ->
    laptop.list()
    phone.put(BOARD, "theirs")
    assertEquals(WriteResult.ChangedMeanwhile, laptop.write(BOARD, "x", null, info("w2")))
    assertEquals("theirs", phone.read(phone.find(BOARD)!!))
    // And once more when both know the folders, with a name that needs care in a search.
    val odd = SyncPaths.design("it's")
    phone.put(odd, "theirs")
    assertEquals(WriteResult.ChangedMeanwhile, laptop.write(odd, "x", null, info("w3")))
  }

  @Test
  fun aDeletedFileIsGoneUnlessItHadChanged() = devices { laptop, phone ->
    val one = laptop.put(BOARD, "one")
    phone.put(BOARD, "two", info("p1", "w1"))
    assertFalse(laptop.delete(one))
    val two = phone.find(BOARD)!!
    assertTrue(phone.delete(two))
    assertFalse(phone.delete(two))
    assertEquals(Listing(emptyList(), folderExists = true), laptop.list())
    assertFalse(phone.delete(one))
    assertEquals(WriteResult.ChangedMeanwhile, laptop.write(BOARD, "x", one, info("w2")))
    laptop.put(BOARD, "again")
    assertEquals("again", phone.read(phone.find(BOARD)!!))
  }

  @Test
  fun theSameNameInTwoFoldersIsTwoFiles() = devices { laptop, phone ->
    laptop.put(BOARD, "live")
    laptop.put(SyncPaths.trashed("a"), "trashed")
    val texts = phone.list().files.associate { it.path to phone.read(it) }
    assertEquals(mapOf(BOARD to "live", SyncPaths.trashed("a") to "trashed"), texts)
  }
}

class InMemoryContractTest :
  RemoteFilesContract({ InMemoryRemote(refusesStaleWrites = false)::connect })

class StrictInMemoryContractTest :
  RemoteFilesContract({ InMemoryRemote(refusesStaleWrites = true)::connect })

class GoogleDriveContractTest : RemoteFilesContract({ FakeDrive { 5_000 }::connect })
