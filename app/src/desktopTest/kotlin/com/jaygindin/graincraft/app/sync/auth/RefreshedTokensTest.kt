package com.jaygindin.graincraft.app.sync.auth

import com.jaygindin.graincraft.app.sync.RemoteException
import com.jaygindin.graincraft.app.sync.RemoteProblem
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest

private const val ME = "maker@example.com"

class RefreshedTokensTest {
  private var now = 0L
  private val google = FakeGoogle { now }.apply { refresh = null }
  private val store = FakeTokenStore().apply { saved[ME] = Secret("refresh-1") }
  private val tokens = RefreshedTokens(google.auth, store, ME, { now })

  private suspend fun problem(call: suspend () -> Unit): RemoteProblem =
    assertFailsWith<RemoteException> { call() }.also { assertNull(it.cause) }.problem

  @Test
  fun oneTokenServesUntilItsLastMinute() = runTest {
    assertEquals(Secret("access-1"), tokens.current())
    now = 3_539_999
    assertEquals(Secret("access-1"), tokens.current())
    now = 3_540_000
    assertEquals(Secret("access-2"), tokens.current())
    assertEquals(listOf("refresh_token", "refresh_token"), google.forms.map { it["grant_type"] })
    assertEquals("refresh-1", google.forms.first()["refresh_token"])
    assertEquals("client-secret", google.forms.first()["client_secret"])
  }

  @Test
  fun callsAtTheSameTimeShareOneRenewal() = runTest {
    List(3) { async { tokens.current() } }.awaitAll()
    assertEquals(1, google.forms.size)
  }

  @Test
  fun theTokensOfANewSignInAreUsedFirst() = runTest {
    val fresh = Tokens(Secret("fresh"), null, 3_600_000)
    assertEquals(Secret("fresh"), RefreshedTokens(google.auth, store, ME, { now }, fresh).current())
  }

  @Test
  fun aRefusedTokenIsReplacedOnce() = runTest {
    val used = tokens.current()
    assertEquals(Secret("access-2"), tokens.insteadOf(used))
    // Another call that was refused with the same old token.
    assertEquals(Secret("access-2"), tokens.insteadOf(used))
    assertEquals(Secret("access-2"), tokens.current())
  }

  @Test
  fun aNewRefreshTokenIsKept() = runTest {
    google.refresh = "refresh-2"
    tokens.current()
    assertEquals(Secret("refresh-2"), store.saved[ME])
  }

  @Test
  fun aSignInGoogleNoLongerAcceptsAsksForAnother() = runTest {
    google.failures += HttpStatusCode.BadRequest to """{"error": "invalid_grant"}"""
    assertEquals(RemoteProblem.SIGN_IN, problem { tokens.current() })
    // Neither Google nor the password store is asked again.
    assertEquals(RemoteProblem.SIGN_IN, problem { tokens.current() })
    assertEquals(0, google.forms.size)
    assertEquals(1, store.loads)
  }

  @Test
  fun aMissingSignInAsksForOneAndLooksOnlyOnce() = runTest {
    store.saved.clear()
    repeat(2) { assertEquals(RemoteProblem.SIGN_IN, problem { tokens.current() }) }
    assertEquals(1, store.loads)
  }

  @Test
  fun otherFailuresPass() = runTest {
    google.offline = true
    assertEquals(RemoteProblem.OFFLINE, problem { tokens.current() })
    google.offline = false
    google.failures += HttpStatusCode.BadRequest to """{"error": "invalid_client"}"""
    assertEquals(RemoteProblem.OTHER, problem { tokens.current() })
    google.failures += HttpStatusCode.ServiceUnavailable to """{"error": "invalid_grant"}"""
    assertEquals(RemoteProblem.OTHER, problem { tokens.current() })
    assertEquals(Secret("access-1"), tokens.current())
  }
}
