package com.jaygindin.graincraft.app.sync.auth

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.ktor.http.parseQueryString
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PAGE =
  "<!doctype html><meta charset=\"utf-8\"><title>GrainCraft Studio</title>" +
    "<p>You can close this tab and go back to GrainCraft Studio.</p>"

/**
 * A web address on this computer alone, open only while a sign-in waits for its answer. Another
 * program can call it too, so an answer without the right [state] is refused and the wait goes on.
 */
internal class LoopbackListener private constructor(private val state: String) : RedirectListener {
  private val answer = CompletableDeferred<RedirectAnswer>()
  private val server =
    HttpServer.create(InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), 0), 0)

  override val address: String = "http://127.0.0.1:${server.address.port}"

  override suspend fun answer(): RedirectAnswer = answer.await()

  override fun close() = server.stop(0)

  private fun start() {
    server.createContext("/") { exchange -> exchange.use(::reply) }
    server.start()
  }

  private fun reply(exchange: HttpExchange) {
    val query = parseQueryString(exchange.requestURI.rawQuery.orEmpty())
    val expected = query["state"] == state && ("code" in query || "error" in query)
    val page = if (expected) PAGE.encodeToByteArray() else ByteArray(0)
    exchange.responseHeaders["Content-Type"] = "text/html; charset=utf-8"
    exchange.responseHeaders["Cache-Control"] = "no-store"
    exchange.responseHeaders["Connection"] = "close"
    exchange.sendResponseHeaders(
      if (expected) HttpURLConnection.HTTP_OK else HttpURLConnection.HTTP_NOT_FOUND,
      if (expected) page.size.toLong() else -1,
    )
    exchange.responseBody.write(page)
    exchange.responseBody.close()
    // Last, because the listener closes as soon as it has its answer.
    if (expected) answer.complete(RedirectAnswer(query["code"]?.let(::Secret)))
  }

  companion object {
    suspend fun open(state: String): LoopbackListener =
      withContext(Dispatchers.IO) { LoopbackListener(state).apply { start() } }
  }
}
