package com.jaygindin.graincraft.app.sync.auth

import com.jaygindin.graincraft.app.sync.RemoteProblem

sealed interface SignInResult {
  /**
   * Nothing has been stored yet.
   *
   * @property account the address the owner knows the account by.
   * @property refresh what to store, or null where the system keeps the sign-in itself.
   */
  class SignedIn(val account: String, val refresh: Secret?, val tokens: Tokens) : SignInResult

  /** The owner said no, or did not allow the app to use its own files. */
  data object Refused : SignInResult

  /** The owner did not finish in time, for example because they closed the browser. */
  data object TimedOut : SignInResult

  data class Failed(val problem: RemoteProblem) : SignInResult
}

/** Asks the owner to sign in. Cancelling the call gives up. */
fun interface SignIn {
  suspend fun signIn(): SignInResult
}

/** Keeps each account's sign-in on this device, outside everything that is synced. */
interface TokenStore {
  suspend fun load(account: String): Secret?

  suspend fun save(account: String, refresh: Secret)

  suspend fun clear(account: String)

  /** True when this system has no password store, so a file only the user can read is used. */
  suspend fun isInFile(account: String): Boolean
}
