package com.jaygindin.graincraft.app.sync.auth

import com.jaygindin.graincraft.app.sync.RemoteException
import com.jaygindin.graincraft.app.sync.RemoteProblem
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// A token is not used in its last minute, so it does not run out on the way.
private const val MARGIN_MILLIS = 60_000L

/** The short-lived tokens that each call to the provider needs. */
interface AccessTokens {
  /** Throws [RemoteException] with [RemoteProblem.SIGN_IN] when the owner has to sign in again. */
  suspend fun current(): Secret

  /** A token to use after the provider refused [used], which may have been replaced already. */
  suspend fun insteadOf(used: Secret): Secret
}

/**
 * Tokens renewed from the stored sign-in when they run out. A new sign-in gets a new one of these.
 *
 * @param latest the tokens the sign-in itself gave, if it just happened.
 */
class RefreshedTokens(
  private val auth: GoogleAuth,
  private val store: TokenStore,
  private val account: String,
  private val clock: () -> Long,
  private var latest: Tokens? = null,
) : AccessTokens {
  private val lock = Mutex()

  // Once refused, a sign-in stays refused; asking again would only bring up the system's prompt.
  private var refused = false

  override suspend fun current(): Secret = lock.withLock {
    latest?.takeIf { it.expiresAtMillis - MARGIN_MILLIS > clock() }?.access ?: renew()
  }

  override suspend fun insteadOf(used: Secret): Secret = lock.withLock {
    latest?.access?.takeIf { it != used } ?: renew()
  }

  private suspend fun renew(): Secret {
    if (refused) throw RemoteException(RemoteProblem.SIGN_IN)
    val refresh = store.load(account)
    if (refresh == null) refuse()
    val tokens =
      try {
        auth.refresh(refresh)
      } catch (e: RemoteException) {
        if (e.problem == RemoteProblem.SIGN_IN) refused = true
        throw e
      }
    tokens.refresh?.let { store.save(account, it) }
    latest = tokens
    return tokens.access
  }

  private fun refuse(): Nothing {
    refused = true
    throw RemoteException(RemoteProblem.SIGN_IN)
  }
}
