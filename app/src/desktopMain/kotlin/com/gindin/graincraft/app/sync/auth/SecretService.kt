package com.gindin.graincraft.app.sync.auth

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.PointerByReference

private const val SCHEMA_ATTRIBUTES = 32
private const val RESERVED = 7

/** The parts of libsecret this app calls; the names and layouts are the library's own. */
@Suppress("FunctionNaming")
internal interface LibSecret : Library {
  @Structure.FieldOrder("name", "type")
  class Attribute : Structure() {
    @JvmField var name: String? = null
    /** 0 is a string. */
    @JvmField var type: Int = 0
  }

  @Structure.FieldOrder("name", "flags", "attributes", "reserved", "pointers")
  class Schema : Structure() {
    @JvmField var name: String? = null
    @JvmField var flags: Int = 0
    @JvmField var attributes: Array<Attribute> = Array(SCHEMA_ATTRIBUTES) { Attribute() }
    @JvmField var reserved: Int = 0
    @JvmField var pointers: Array<Pointer?> = arrayOfNulls(RESERVED)
  }

  fun secret_password_store_sync(
    schema: Schema,
    collection: String,
    label: String,
    password: String,
    cancellable: Pointer?,
    error: PointerByReference,
    vararg attributes: String?,
  ): Boolean

  fun secret_password_lookup_sync(
    schema: Schema,
    cancellable: Pointer?,
    error: PointerByReference,
    vararg attributes: String?,
  ): Pointer?

  fun secret_password_clear_sync(
    schema: Schema,
    cancellable: Pointer?,
    error: PointerByReference,
    vararg attributes: String?,
  ): Boolean

  fun secret_password_free(password: Pointer)
}

@Suppress("FunctionNaming")
internal interface GLib : Library {
  fun g_error_free(error: Pointer)
}

/** The app's name in the Secret Service. Passwords are found by it, so it is part of saved data. */
internal const val SECRET_SCHEMA = "com.gindin.graincraft"

/** The name versions before 0.120 saved sign-ins under. */
internal const val EARLIER_SECRET_SCHEMA = "com.jaygindin.graincraft"

/**
 * GNOME Keyring, KWallet or any other Secret Service on Linux, through libsecret. It finds only
 * what was saved under [schemaName].
 */
internal class SecretService(private val schemaName: String) : PasswordStore {
  private val secret by lazy { load("secret-1", LibSecret::class.java) }
  private val glib by lazy { load("glib-2.0", GLib::class.java) }

  private val schema by lazy {
    LibSecret.Schema().apply {
      name = schemaName
      attributes[0].name = "service"
      attributes[1].name = "account"
    }
  }

  override fun read(account: String): String? = checked { error ->
    val found = secret.secret_password_lookup_sync(schema, null, error, *attributesOf(account))
    found?.let {
      try {
        it.getString(0, "UTF-8")
      } finally {
        secret.secret_password_free(it)
      }
    }
  }

  override fun write(account: String, password: String) {
    checked { error ->
      secret.secret_password_store_sync(
        schema,
        "default",
        labelOf(account),
        password,
        null,
        error,
        *attributesOf(account),
      )
    }
  }

  override fun delete(account: String) {
    checked { secret.secret_password_clear_sync(schema, null, it, *attributesOf(account)) }
  }

  // The list ends with a null, which is how the library finds its end.
  private fun attributesOf(account: String): Array<String?> =
    arrayOf("service", SERVICE, "account", account, null)

  private fun <T> checked(call: (PointerByReference) -> T): T {
    val error = PointerByReference()
    val result = call(error)
    val problem = error.value ?: return result
    glib.g_error_free(problem)
    throw PasswordStoreException()
  }
}

internal const val SERVICE = "Google Drive"

/** What the owner sees in their system's list of passwords. */
internal fun labelOf(account: String) = "GrainCraft Studio: $SERVICE ($account)"

/** A system library, or a [PasswordStoreException] when this system does not have it. */
internal fun <T : Library> load(
  name: String,
  type: Class<T>,
  options: Map<String, Any>? = null,
): T =
  try {
    Native.load(name, type, options ?: mapOf(Library.OPTION_STRING_ENCODING to "UTF-8"))
  } catch (_: UnsatisfiedLinkError) {
    throw PasswordStoreException()
  }
