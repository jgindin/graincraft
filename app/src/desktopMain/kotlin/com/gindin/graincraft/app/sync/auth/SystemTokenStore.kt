package com.gindin.graincraft.app.sync.auth

import com.gindin.graincraft.app.platform.isWindows
import com.gindin.graincraft.app.sync.contentId
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.attribute.PosixFilePermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The system's own store of passwords. Calls block, and may ask the user to unlock it. */
internal interface PasswordStore {
  fun read(account: String): String?

  fun write(account: String, password: String)

  fun delete(account: String)
}

/** The password store is missing, locked or broken. It never says what was being stored. */
internal class PasswordStoreException : Exception("The system's password store did not answer")

/**
 * Keeps passwords in [current], and moves there any it finds in [earlier], so that someone signed
 * in before the app changed its name in the store stays signed in.
 */
internal class MovedPasswords(
  private val current: PasswordStore,
  private val earlier: PasswordStore,
) : PasswordStore {
  override fun read(account: String): String? =
    current.read(account) ?: earlier.read(account)?.also { write(account, it) }

  override fun write(account: String, password: String) {
    current.write(account, password)
    earlier.delete(account)
  }

  override fun delete(account: String) {
    current.delete(account)
    earlier.delete(account)
  }
}

/** The password store of the system called [osName], or null where the app knows none. */
internal fun passwordStore(osName: String): PasswordStore? =
  when {
    isWindows(osName) -> CredentialManager()
    osName.startsWith("Linux", ignoreCase = true) ->
      MovedPasswords(SecretService(SECRET_SCHEMA), SecretService(EARLIER_SECRET_SCHEMA))
    else -> null
  }

/**
 * Keeps sign-ins in [passwords], or in files under [folder] that only the user can read when that
 * does not work.
 */
internal class SystemTokenStore(private val passwords: PasswordStore?, private val folder: Path) :
  TokenStore {
  override suspend fun load(account: String): Secret? =
    withContext(Dispatchers.IO) {
      // The file first: it exists only when the last save could not use the password store.
      val file = fileOf(account)
      val saved = if (Files.exists(file)) Files.readString(file) else trying { it.read(account) }
      saved?.let(::Secret)
    }

  override suspend fun save(account: String, refresh: Secret) =
    withContext(Dispatchers.IO) {
      val stored = trying { it.write(account, refresh.value) } != null
      if (stored) deleteFile(account) else writeFile(account, refresh)
    }

  override suspend fun clear(account: String) =
    withContext(Dispatchers.IO) {
      deleteFile(account)
      trying { it.delete(account) }
      Unit
    }

  override suspend fun isInFile(account: String): Boolean =
    withContext(Dispatchers.IO) { Files.exists(fileOf(account)) }

  /** Null when there is no password store or it failed. */
  private fun <T> trying(action: (PasswordStore) -> T): T? =
    try {
      passwords?.let(action)
    } catch (_: PasswordStoreException) {
      null
    }

  // Named by a digest, so the account's address is not left in a file name.
  private fun fileOf(account: String) = folder.resolve("${contentId(account)}.sign-in")

  private fun deleteFile(account: String) {
    Files.deleteIfExists(fileOf(account))
  }

  private fun writeFile(account: String, refresh: Secret) {
    Files.createDirectories(folder)
    val target = fileOf(account)
    val temp = target.resolveSibling("${target.fileName}.tmp")
    Files.deleteIfExists(temp)
    // Closed to others from the moment it exists. A Windows profile folder is closed already.
    if ("posix" in temp.fileSystem.supportedFileAttributeViews())
      Files.createFile(
        temp,
        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
      )
    Files.writeString(temp, refresh.value)
    Files.move(temp, target, ATOMIC_MOVE, REPLACE_EXISTING)
  }
}
