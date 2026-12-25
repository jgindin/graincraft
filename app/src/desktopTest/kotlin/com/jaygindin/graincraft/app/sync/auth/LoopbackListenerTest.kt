package com.jaygindin.graincraft.app.sync.auth

import java.io.IOException
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** The listener as a browser finds it. */
class LoopbackListenerTest {
  private val http = HttpClient.newHttpClient()

  private fun visit(address: String) =
    http.send(HttpRequest.newBuilder(URI(address)).build(), BodyHandlers.ofString())

  private fun listening(test: suspend (LoopbackListener) -> Unit) =
    runBlocking<Unit> {
      val listener = LoopbackListener.open("right")
      try {
        test(listener)
      } finally {
        listener.close()
      }
    }

  @Test
  fun takesTheCodeAndSaysTheTabCanBeClosed() = listening { listener ->
    val page = visit("${listener.address}/?state=right&code=4%2Fabc&scope=x")
    assertEquals(200, page.statusCode())
    assertTrue("You can close this tab and go back to GrainCraft Studio." in page.body())
    assertTrue("abc" !in page.body())
    assertEquals(Secret("4/abc"), withTimeout(5000) { listener.answer() }.code)
  }

  @Test
  fun takesARefusal() = listening { listener ->
    visit("${listener.address}/?state=right&error=access_denied")
    assertNull(withTimeout(5000) { listener.answer() }.code)
  }

  @Test
  fun otherVisitsAreTurnedAwayAndTheWaitGoesOn() = listening { listener ->
    for (path in
      listOf(
        "/",
        "/favicon.ico",
        "/?code=a",
        "/?state=wrong&code=a",
        "/?state=right",
      )) assertEquals(404, visit(listener.address + path).statusCode(), path)
    assertNull(withTimeoutOrNull(50) { listener.answer() })
    visit("${listener.address}/?state=right&code=good")
    assertEquals(Secret("good"), withTimeout(5000) { listener.answer() }.code)
  }

  @Test
  fun listensOnThisComputerAloneAndOnAFreePort() = listening { listener ->
    val port = URI(listener.address).port
    assertTrue(listener.address.startsWith("http://127.0.0.1:"))
    val other = LoopbackListener.open("right")
    assertNotEquals(listener.address, other.address)
    other.close()
    val outside =
      NetworkInterface.networkInterfaces()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses() }
        .filter { it.address.size == 4 }
        .toList()
    for (address: InetAddress in outside) assertFailsWith<IOException> { Socket(address, port) }
  }

  @Test
  fun nothingListensOnceItIsClosed() = listening { listener ->
    listener.close()
    assertFailsWith<IOException> { visit("${listener.address}/?state=right&code=a") }
  }
}
