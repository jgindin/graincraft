package com.jaygindin.graincraft.app.sync.auth

import com.jaygindin.graincraft.app.sync.RemoteException
import com.jaygindin.graincraft.app.sync.RemoteProblem
import io.ktor.client.HttpClient
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A system that keeps the owner's Google accounts itself, as Android does, and lends the app a
 * short-lived token for one. Its calls throw [RemoteException] when Google cannot be asked.
 */
interface AccountGrants {
  /** Lets the owner choose an account and allow the app; null when they do not. */
  suspend fun ask(): Secret?

  /** A token for [account] without showing anything; null when the owner has to be asked. */
  suspend fun quietly(account: String): Secret?

  /** Stops the system from giving out [token], which it may keep for longer than it works. */
  suspend fun forget(token: Secret)
}

/** Signs in with an account the system already has, so there is nothing for the app to store. */
class GrantedSignIn(
  private val http: HttpClient,
  private val grants: AccountGrants,
  private val clock: () -> Long,
) : SignIn {
  override suspend fun signIn(): SignInResult =
    try {
      when (val token = grants.ask()) {
        null -> SignInResult.Refused
        else -> {
          val tokens = Tokens(token, refresh = null, expiresAtMillis = clock())
          SignInResult.SignedIn(accountOf(http, token), refresh = null, tokens)
        }
      }
    } catch (e: RemoteException) {
      SignInResult.Failed(e.problem)
    }
}

/**
 * Tokens the system lends for [account]. It does not say when they run out, so one is used until
 * Google refuses it.
 *
 * @param latest the token the sign-in itself gave, if it just happened.
 */
class GrantedTokens(
  private val grants: AccountGrants,
  private val account: String,
  private var latest: Secret? = null,
) : AccessTokens {
  private val lock = Mutex()

  override suspend fun current(): Secret = lock.withLock { latest ?: renew() }

  override suspend fun insteadOf(used: Secret): Secret = lock.withLock {
    latest?.takeIf { it != used }
      ?: run {
        latest = null
        grants.forget(used)
        renew()
      }
  }

  private suspend fun renew(): Secret {
    val token = grants.quietly(account) ?: throw RemoteException(RemoteProblem.SIGN_IN)
    latest = token
    return token
  }
}

/** For a system that keeps the sign-ins itself. */
object NothingToKeep : TokenStore {
  override suspend fun load(account: String): Secret? = null

  override suspend fun save(account: String, refresh: Secret) =
    error("The system keeps this sign-in")

  override suspend fun clear(account: String) = Unit

  override suspend fun isInFile(account: String): Boolean = false
}
