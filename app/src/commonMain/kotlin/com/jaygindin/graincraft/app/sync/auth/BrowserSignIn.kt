package com.jaygindin.graincraft.app.sync.auth

import com.jaygindin.graincraft.app.platform.ExternalBrowser
import com.jaygindin.graincraft.app.sync.RemoteException
import com.jaygindin.graincraft.app.sync.RemoteProblem
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException

private val PATIENCE = 5.minutes

/** What the browser brought back; [code] is null when the owner said no. */
class RedirectAnswer(val code: Secret?)

/** Waits on this device for the browser to come back from the provider's page. */
interface RedirectListener {
  /** Where the provider sends the browser. */
  val address: String

  suspend fun answer(): RedirectAnswer

  fun close()
}

/**
 * Signs in through the owner's own browser, so the app never sees a password.
 *
 * @param sha256 the platform's hash.
 * @param listen starts waiting for an answer that carries the given state.
 */
class BrowserSignIn(
  private val auth: GoogleAuth,
  private val browser: ExternalBrowser,
  private val sha256: (ByteArray) -> ByteArray,
  private val listen: suspend (state: String) -> RedirectListener,
) : SignIn {
  override suspend fun signIn(): SignInResult =
    try {
      withTimeoutOrNull(PATIENCE) { ask() } ?: SignInResult.TimedOut
    } catch (e: RemoteException) {
      SignInResult.Failed(e.problem)
    } catch (_: IOException) {
      SignInResult.Failed(RemoteProblem.OTHER)
    }

  private suspend fun ask(): SignInResult {
    val state = randomText()
    val verifier = Secret(randomText())
    val listener = listen(state)
    val answer =
      try {
        browser.openPage(auth.signInPage(listener.address, state, challengeOf(verifier)))
        listener.answer()
      } finally {
        listener.close()
      }
    val tokens = answer.code?.let { auth.exchange(it, verifier, listener.address) }
    val refresh = tokens?.refresh ?: return SignInResult.Refused
    return SignInResult.SignedIn(auth.account(tokens.access), refresh, tokens)
  }

  /** Proves at the end that whoever brings the code is who asked for it (PKCE). */
  private fun challengeOf(verifier: Secret): String =
    Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
      .encode(sha256(verifier.value.encodeToByteArray()))
}

/** 64 characters nobody can guess: random UUIDs come from the system's secure generator. */
@OptIn(ExperimentalUuidApi::class)
private fun randomText(): String = Uuid.random().toHexString() + Uuid.random().toHexString()
