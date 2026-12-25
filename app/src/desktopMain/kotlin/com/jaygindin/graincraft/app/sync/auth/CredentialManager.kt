package com.jaygindin.graincraft.app.sync.auth

import com.sun.jna.LastErrorException
import com.sun.jna.Memory
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import com.sun.jna.platform.win32.WinBase.FILETIME
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions

private const val GENERIC = 1
/** Kept on this computer and not copied to others by a company network. */
private const val THIS_COMPUTER = 2
private const val NOT_FOUND = 1168

/** The parts of Windows' credential functions this app calls; the names are Windows' own. */
@Suppress("FunctionNaming")
internal interface Credentials : StdCallLibrary {
  @Structure.FieldOrder(
    "flags",
    "type",
    "target",
    "comment",
    "lastWritten",
    "size",
    "blob",
    "persist",
    "attributeCount",
    "attributes",
    "alias",
    "user",
  )
  open class Credential() : Structure() {
    @JvmField var flags: Int = 0
    @JvmField var type: Int = GENERIC
    @JvmField var target: WString? = null
    @JvmField var comment: WString? = null
    @JvmField var lastWritten: FILETIME = FILETIME()
    @JvmField var size: Int = 0
    @JvmField var blob: Pointer? = null
    @JvmField var persist: Int = THIS_COMPUTER
    @JvmField var attributeCount: Int = 0
    @JvmField var attributes: Pointer? = null
    @JvmField var alias: WString? = null
    @JvmField var user: WString? = null

    constructor(memory: Pointer) : this() {
      useMemory(memory)
      read()
    }
  }

  @Throws(LastErrorException::class) fun CredWriteW(credential: Credential, flags: Int): Boolean

  @Throws(LastErrorException::class)
  fun CredReadW(target: WString, type: Int, flags: Int, found: PointerByReference): Boolean

  @Throws(LastErrorException::class)
  fun CredDeleteW(target: WString, type: Int, flags: Int): Boolean

  fun CredFree(found: Pointer)
}

/** Windows Credential Manager. */
internal class CredentialManager : PasswordStore {
  private val windows by lazy {
    load("Advapi32", Credentials::class.java, W32APIOptions.UNICODE_OPTIONS)
  }

  override fun read(account: String): String? = unlessMissing {
    val found = PointerByReference()
    windows.CredReadW(WString(labelOf(account)), GENERIC, 0, found)
    try {
      val credential = Credentials.Credential(found.value)
      credential.blob?.getByteArray(0, credential.size)?.decodeToString()
    } finally {
      windows.CredFree(found.value)
    }
  }

  override fun write(account: String, password: String) {
    val bytes = password.encodeToByteArray()
    Memory(bytes.size.toLong()).use { memory ->
      memory.write(0, bytes, 0, bytes.size)
      val credential =
        Credentials.Credential().apply {
          target = WString(labelOf(account))
          user = WString(account)
          size = bytes.size
          blob = memory
        }
      unlessMissing { windows.CredWriteW(credential, 0) } ?: throw PasswordStoreException()
      memory.clear()
    }
  }

  override fun delete(account: String) {
    unlessMissing { windows.CredDeleteW(WString(labelOf(account)), GENERIC, 0) }
  }

  /** Null when there is no such password. */
  private fun <T> unlessMissing(call: () -> T): T? =
    try {
      call()
    } catch (e: LastErrorException) {
      if (e.errorCode != NOT_FOUND) throw PasswordStoreException()
      null
    }
}
