package com.jaygindin.graincraft.app.sync.auth

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import java.io.IOException
import kotlinx.coroutines.Dispatchers

/** Google's token and account addresses. It says what it was asked, and can be made to fail. */
class FakeGoogle(clock: () -> Long = { 0 }) {
  /** The form of every request for tokens. */
  val forms = mutableListOf<Parameters>()
  var offline = false

  /** The status and body of the next answers, in order; after them everything succeeds. */
  val failures = ArrayDeque<Pair<HttpStatusCode, String>>()

  var scope = "openid $DRIVE_FILE_SCOPE"

  /** The refresh token in the next answer, or null for none. */
  var refresh: String? = "refresh-1"

  private var issued = 0

  private val http =
    HttpClient(MockEngine) {
      engine {
        // On the caller's thread, so that a test's virtual time does not run ahead of an answer.
        dispatcher = Dispatchers.Unconfined
        addHandler { request ->
          if (offline) throw IOException("no route to secret-host")
          failures.removeFirstOrNull()?.let { (status, body) -> respond(body, status) }
            ?: if (request.url.encodedPath == "/token") tokens(request) else account(request)
        }
      }
    }

  val auth =
    GoogleAuth(
      http,
      OAuthClient(Secret("client-id"), Secret("client-secret")),
      clock,
    )

  private fun MockRequestHandleScope.tokens(request: HttpRequestData) = run {
    forms += (request.body as FormDataContent).formData
    val renewed = refresh?.let { """"refresh_token": "$it",""" }.orEmpty()
    respond(
      """{"access_token": "access-${++issued}", $renewed "expires_in": 3600,
        "scope": "$scope", "token_type": "Bearer", "later": 1}""",
    )
  }

  private fun MockRequestHandleScope.account(request: HttpRequestData) = run {
    val known = request.headers[HttpHeaders.Authorization] == "Bearer access-$issued"
    if (known && request.url.host == "www.googleapis.com")
      respond("""{"user": {"emailAddress": "maker@example.com"}}""")
    else respond("", HttpStatusCode.Unauthorized)
  }
}

/** Sign-ins kept in memory. */
class FakeTokenStore : TokenStore {
  val saved = mutableMapOf<String, Secret>()
  var loads = 0

  override suspend fun load(account: String): Secret? {
    loads++
    return saved[account]
  }

  override suspend fun save(account: String, refresh: Secret) {
    saved[account] = refresh
  }

  override suspend fun clear(account: String) {
    saved -= account
  }

  override suspend fun isInFile(account: String) = false
}
