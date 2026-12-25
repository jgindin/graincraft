package com.jaygindin.graincraft.app.sync.auth

import com.jaygindin.graincraft.app.sync.RemoteProblem
import com.jaygindin.graincraft.app.testutil.FakeExternalBrowser
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import java.io.IOException
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserSignInTest {
  private val google = FakeGoogle()
  private val browser = FakeExternalBrowser()
  private val answer = CompletableDeferred<RedirectAnswer>()
  private val states = mutableListOf<String>()
  private var closed = 0

  private val signIn =
    BrowserSignIn(google.auth, browser, ::sha256) { state ->
      states += state
      object : RedirectListener {
        override val address = "http://127.0.0.1:4000"

        override suspend fun answer() = answer.await()

        override fun close() {
          closed++
        }
      }
    }

  private val page
    get() = Url(browser.openedPages.last())

  private fun TestScope.start() = async { signIn.signIn() }.also { runCurrent() }

  @Test
  fun signsInWithTheCodeAndTheProofOfWhoAsked() = runTest {
    val result = start()
    assertEquals("accounts.google.com", page.host)
    assertEquals(DRIVE_FILE_SCOPE, page.parameters["scope"])
    assertEquals("client-id", page.parameters["client_id"])
    assertEquals("code", page.parameters["response_type"])
    assertEquals("http://127.0.0.1:4000", page.parameters["redirect_uri"])
    assertEquals(states.single(), page.parameters["state"])
    assertEquals("S256", page.parameters["code_challenge_method"])
    assertEquals(0, closed)

    answer.complete(RedirectAnswer(Secret("the-code")))
    val signedIn = assertIs<SignInResult.SignedIn>(result.await())
    assertEquals("maker@example.com", signedIn.account)
    assertEquals(Secret("refresh-1"), signedIn.refresh)
    assertEquals(Secret("access-1"), signedIn.tokens.access)
    assertEquals(1, closed)

    val form = google.forms.single()
    assertEquals("authorization_code", form["grant_type"])
    assertEquals("the-code", form["code"])
    assertEquals("client-secret", form["client_secret"])
    assertEquals("http://127.0.0.1:4000", form["redirect_uri"])
    val verifier = form["code_verifier"].orEmpty()
    assertTrue(verifier.length in 43..128)
    // The page's address, which other programs may see, must not give the proof away.
    assertTrue(verifier !in browser.openedPages.single())
    val challenge = Base64.UrlSafe.encode(sha256(verifier.encodeToByteArray())).trimEnd('=')
    assertEquals(challenge, page.parameters["code_challenge"])
  }

  @Test
  fun everySignInHasItsOwnStateAndProof() = runTest {
    answer.complete(RedirectAnswer(null))
    val pages = List(2) { signIn.signIn().let { page.parameters } }
    assertNotEquals(pages[0]["state"], pages[1]["state"])
    assertNotEquals(pages[0]["code_challenge"], pages[1]["code_challenge"])
    assertNotEquals(pages[0]["state"], pages[0]["code_challenge"])
  }

  @Test
  fun sayingNoIsRefused() = runTest {
    answer.complete(RedirectAnswer(null))
    assertEquals(SignInResult.Refused, signIn.signIn())
    assertEquals(emptyList(), google.forms)
    assertEquals(1, closed)
  }

  @Test
  fun signingInWithoutAllowingTheFilesIsRefused() = runTest {
    google.scope = "openid"
    answer.complete(RedirectAnswer(Secret("code")))
    assertEquals(SignInResult.Refused, signIn.signIn())
  }

  @Test
  fun givesUpAfterFiveMinutes() = runTest {
    assertEquals(SignInResult.TimedOut, signIn.signIn())
    assertEquals(300_000, currentTime)
    assertEquals(1, closed)
  }

  @Test
  fun cancellingStopsListening() = runTest {
    val result = start()
    advanceTimeBy(1000)
    result.cancel()
    runCurrent()
    assertEquals(1, closed)
  }

  @Test
  fun failuresSayWhatKindTheyAreAndNothingElse() = runTest {
    answer.complete(RedirectAnswer(Secret("the-code")))
    google.offline = true
    assertEquals(SignInResult.Failed(RemoteProblem.OFFLINE), signIn.signIn())
    google.offline = false
    google.failures += HttpStatusCode.InternalServerError to "the-code"
    assertEquals(SignInResult.Failed(RemoteProblem.OTHER), signIn.signIn())
    google.failures += HttpStatusCode.OK to "not json"
    assertEquals(SignInResult.Failed(RemoteProblem.OTHER), signIn.signIn())
  }

  @Test
  fun aComputerThatCannotListenFails() = runTest {
    val deaf = BrowserSignIn(google.auth, browser, ::sha256) { throw IOException() }
    assertEquals(SignInResult.Failed(RemoteProblem.OTHER), deaf.signIn())
    assertEquals(emptyList(), browser.openedPages)
  }

  @Test
  fun secretsDoNotPrintThemselves() = runTest {
    answer.complete(RedirectAnswer(Secret("the-code")))
    val result = assertIs<SignInResult.SignedIn>(signIn.signIn())
    val printed = listOf(result, result.refresh, result.tokens, google.auth).joinToString()
    for (secret in listOf("refresh-1", "access-1", "maker@", "client-secret")) assertTrue(
      secret !in printed,
      printed,
    )
  }
}
