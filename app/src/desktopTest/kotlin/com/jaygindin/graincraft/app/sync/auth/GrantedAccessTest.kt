package com.jaygindin.graincraft.app.sync.auth

import com.jaygindin.graincraft.app.sync.RemoteException
import com.jaygindin.graincraft.app.sync.RemoteProblem
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest

private const val ME = "maker@example.com"

/** Hands out "token-1", "token-2", ... and keeps giving the same one until told to forget it. */
private class FakeGrants : AccountGrants {
  var allowed = true
  var problem: RemoteProblem? = null
  val asked = mutableListOf<String>()
  private var issued = 1

  private fun token(): Secret? {
    problem?.let { throw RemoteException(it) }
    return if (allowed) Secret("token-$issued") else null
  }

  override suspend fun ask(): Secret? = token()

  override suspend fun quietly(account: String): Secret? {
    asked += account
    return token()
  }

  override suspend fun forget(token: Secret) {
    if (token == Secret("token-$issued")) issued++
  }
}

class GrantedTokensTest {
  private val grants = FakeGrants()
  private val tokens = GrantedTokens(grants, ME)

  @Test
  fun oneTokenServesUntilItIsRefused() = runTest {
    repeat(3) { assertEquals(Secret("token-1"), tokens.current()) }
    assertEquals(listOf(ME), grants.asked)
    assertEquals(Secret("token-2"), tokens.insteadOf(Secret("token-1")))
    assertEquals(Secret("token-2"), tokens.current())
  }

  @Test
  fun callsRefusedWithTheSameTokenShareOneRenewal() = runTest {
    val used = tokens.current()
    val renewed = List(3) { async { tokens.insteadOf(used) } }.awaitAll()
    assertEquals(List(3) { Secret("token-2") }, renewed)
    assertEquals(2, grants.asked.size)
  }

  @Test
  fun theTokenOfANewSignInIsUsedFirst() = runTest {
    assertEquals(Secret("fresh"), GrantedTokens(grants, ME, Secret("fresh")).current())
    assertEquals(emptyList(), grants.asked)
  }

  @Test
  fun anOwnerWhoTookTheAccessBackIsAskedToSignIn() = runTest {
    grants.allowed = false
    val failure = assertFailsWith<RemoteException> { tokens.current() }
    assertEquals(RemoteProblem.SIGN_IN, failure.problem)
    grants.allowed = true
    assertEquals(Secret("token-1"), tokens.current())
  }

  @Test
  fun aTokenRefusedWhileOfflineIsNotUsedAgain() = runTest {
    val used = tokens.current()
    grants.problem = RemoteProblem.OFFLINE
    val failure = assertFailsWith<RemoteException> { tokens.insteadOf(used) }
    assertEquals(RemoteProblem.OFFLINE, failure.problem)
    grants.problem = null
    assertEquals(Secret("token-2"), tokens.current())
  }
}

class GrantedSignInTest {
  private val grants = FakeGrants()
  private val http =
    HttpClient(
      MockEngine { request ->
        if (request.headers[HttpHeaders.Authorization] == "Bearer token-1")
          respond("""{"user": {"emailAddress": "$ME"}}""")
        else respond("", HttpStatusCode.Unauthorized)
      },
    )
  private val signIn = GrantedSignIn(http, grants) { 42L }

  @Test
  fun namesTheAccountTheOwnerChoseAndStoresNothing() = runTest {
    val result = assertIs<SignInResult.SignedIn>(signIn.signIn())
    assertEquals(ME, result.account)
    assertNull(result.refresh)
    assertEquals(Secret("token-1"), result.tokens.access)
  }

  @Test
  fun anOwnerWhoSaysNoIsNotConnected() = runTest {
    grants.allowed = false
    assertEquals(SignInResult.Refused, signIn.signIn())
  }

  @Test
  fun aFailureSaysWhatKindItWas() = runTest {
    grants.problem = RemoteProblem.OFFLINE
    assertEquals(SignInResult.Failed(RemoteProblem.OFFLINE), signIn.signIn())
  }
}
