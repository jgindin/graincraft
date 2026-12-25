package com.jaygindin.graincraft.app.sync.auth

import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.exists
import kotlin.io.path.getPosixFilePermissions
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

private const val ME = "maker@example.com"

private class FakePasswords : PasswordStore {
  val saved = mutableMapOf<String, String>()
  var broken = false

  private fun <T> working(action: () -> T): T =
    if (broken) throw PasswordStoreException() else action()

  override fun read(account: String) = working { saved[account] }

  override fun write(account: String, password: String) = working { saved[account] = password }

  override fun delete(account: String) = working { saved.remove(account).let {} }
}

class SystemTokenStoreTest {
  private val root: Path = Files.createTempDirectory("sign-in")
  private val folder = root.resolve("sync")
  private val passwords = FakePasswords()
  private val store = SystemTokenStore(passwords, folder)

  @AfterTest fun cleanUp() = root.toFile().deleteRecursively().let {}

  @Test
  fun usesThePasswordStoreAndNoFile() =
    runBlocking<Unit> {
      assertNull(store.load(ME))
      store.save(ME, Secret("one"))
      assertEquals(Secret("one"), store.load(ME))
      assertEquals("one", passwords.saved[ME])
      assertFalse(folder.exists())
      assertFalse(store.isInFile(ME))
      store.clear(ME)
      assertNull(store.load(ME))
      assertEquals(emptyMap(), passwords.saved)
    }

  @Test
  fun withoutAPasswordStoreAFileOnlyTheUserCanReadServes() =
    runBlocking<Unit> {
      for (none in listOf(null, FakePasswords().apply { broken = true })) {
        val filed = SystemTokenStore(none, folder)
        filed.save(ME, Secret("old"))
        filed.save(ME, Secret("one"))
        assertEquals(Secret("one"), filed.load(ME))
        assertTrue(filed.isInFile(ME))
        val file = folder.listDirectoryEntries().single()
        assertFalse("maker" in file.name)
        if ("posix" in file.fileSystem.supportedFileAttributeViews())
          assertEquals(
            setOf("OWNER_READ", "OWNER_WRITE"),
            file.getPosixFilePermissions().map { it.name }.toSet(),
          )
        filed.clear(ME)
        assertEquals(emptyList(), folder.listDirectoryEntries())
      }
    }

  @Test
  fun theNewestSignInWinsWhicheverPlaceItIsIn() =
    runBlocking<Unit> {
      store.save(ME, Secret("one"))
      passwords.broken = true
      store.save(ME, Secret("two"))
      passwords.broken = false
      assertEquals(Secret("two"), store.load(ME))
      store.save(ME, Secret("three"))
      assertFalse(store.isInFile(ME))
      assertEquals(Secret("three"), store.load(ME))
    }

  @Test
  fun eachSystemHasItsOwnPasswordStore() {
    assertIs<SecretService>(passwordStore("Linux"))
    assertIs<CredentialManager>(passwordStore("Windows 11"))
    assertNull(passwordStore("Mac OS X"))
  }
}

/**
 * The real password store of this computer. It writes there, so it runs only when asked to, as the
 * Windows jobs on GitHub do.
 */
class RealPasswordStoreTest {
  @Test
  fun keepsReplacesAndForgetsAPassword() {
    assumeTrue(System.getenv("GRAINCRAFT_TEST_PASSWORD_STORE") == "true")
    val store = checkNotNull(passwordStore(System.getProperty("os.name")))
    val account = "test-${UUID.randomUUID()}@example.com"
    try {
      assertNull(store.read(account))
      store.write(account, "one")
      store.write(account, "zwölf/_-.${"x".repeat(500)}")
      assertEquals("zwölf/_-.${"x".repeat(500)}", store.read(account))
      assertNull(store.read("other-$account"))
    } finally {
      store.delete(account)
    }
    assertNull(store.read(account))
    store.delete(account)
  }
}
